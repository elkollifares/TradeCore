package com.tradecore.ai.tool;

import com.tradecore.ai.api.AssistantContracts.CallerContext;
import com.tradecore.ai.api.AssistantExceptions.InvalidToolInputException;
import com.tradecore.ai.api.AssistantExceptions.UnauthorizedDataAccessException;
import com.tradecore.ai.client.TradeCoreReadClient;
import com.tradecore.ai.client.TradeCoreReadClient.InstrumentView;
import com.tradecore.ai.client.TradeCoreReadClient.RiskExposure;
import com.tradecore.ai.service.FinancialReconciliationService;
import com.tradecore.ai.service.FinancialReconciliationService.ConsistencyReport;
import com.tradecore.common.api.Contracts.AccountView;
import com.tradecore.common.api.Contracts.AccountReferenceView;
import com.tradecore.common.api.Contracts.OrderView;
import com.tradecore.common.api.Contracts.PositionView;
import com.tradecore.common.api.Contracts.SettlementView;
import com.tradecore.common.api.Contracts.TradeView;
import com.tradecore.common.api.Contracts.TransactionView;
import com.tradecore.common.api.TradingTypes.OrderStatus;
import com.tradecore.common.api.TradingTypes.OrderType;
import com.tradecore.common.api.TradingTypes.SettlementStatus;
import com.tradecore.common.api.TradingTypes.Side;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public class TradeCoreTools {
  private final TradeCoreReadClient client;
  private final FinancialReconciliationService reconciliation;
  private final CallerContext caller;
  private List<AccountView> authorizedAccounts;
  private List<AccountReferenceView> accountReferences;
  private List<InstrumentView> activeInstruments;
  private List<TradeView> authorizedTrades;

  public TradeCoreTools(TradeCoreReadClient client, FinancialReconciliationService reconciliation,
                        CallerContext caller) {
    this.client = client;
    this.reconciliation = reconciliation;
    this.caller = caller;
  }

  @Tool(description = "Get the authenticated user's actual account balances. "
      + "Use this before answering any cash or reservation question.")
  public List<AccountView> getAccountBalance() {
    return accounts();
  }

  @Tool(description = "Get actual portfolio positions for every account owned by the authenticated user. "
      + "Prefer accountReference and instrumentSymbol in user-facing answers; UUIDs are trace identifiers.")
  public List<PortfolioPositionSummary> getPortfolioPositions() {
    return accounts().stream().flatMap(account -> client.positions(caller, account.id()).stream()
        .map(position -> new PortfolioPositionSummary(account.id(), account.accountNumber(),
            position.instrumentId(), instrumentSymbol(position.instrumentId()), position.quantity(),
            position.reservedQuantity()))).toList();
  }

  @Tool(description = "Get actual executed trades for every account owned by the authenticated user. "
      + "Prefer instrumentSymbol in user-facing answers; UUIDs are retained for traceability.")
  public List<TradeSummary> getTradeHistory() {
    return rawAuthorizedTrades().stream().map(this::tradeSummary).toList();
  }

  @Tool(description = "Get the authenticated user's order history, including rejection reasons and fill status. "
      + "Prefer accountReference and instrumentSymbol in user-facing answers; UUIDs are trace identifiers.")
  public List<OrderSummary> getOrderHistory() {
    return accounts().stream().flatMap(account -> client.orders(caller, account.id()).stream()
        .map(order -> orderSummary(order, account.accountNumber()))).toList();
  }

  @Tool(description = "Get one order by UUID after verifying that it belongs to the authenticated user.")
  public OrderSummary getOrderDetails(
      @ToolParam(description = "Order UUID displayed by TradeCore") String orderId) {
    OrderView order = client.order(caller, uuid(orderId, "orderId"));
    assertOwned(order.accountId());
    return orderSummary(order, accountReference(order.accountId()));
  }

  @Tool(description = "Get settlement history only for trades belonging to the authenticated user's accounts. "
      + "Prefer instrumentSymbol in user-facing answers; trade UUIDs are retained for traceability.")
  public List<SettlementSummary> getSettlementHistory() {
    Map<UUID, TradeView> tradesById = rawAuthorizedTrades().stream()
        .collect(Collectors.toMap(TradeView::id, Function.identity(), (first, ignored) -> first));
    return client.settlements(caller).stream().filter(item -> tradesById.containsKey(item.tradeId()))
        .map(item -> settlementSummary(item, tradesById.get(item.tradeId()))).toList();
  }

  @Tool(description = "Get one settlement by UUID after verifying that its trade belongs to the authenticated user.")
  public SettlementSummary getSettlementStatus(
      @ToolParam(description = "Settlement UUID displayed by TradeCore") String settlementId) {
    UUID id = uuid(settlementId, "settlementId");
    return getSettlementHistory().stream().filter(item -> item.id().equals(id)).findFirst()
        .orElseThrow(UnauthorizedDataAccessException::new);
  }

  @Tool(description = "Get live risk exposure. Only RISK_MANAGER or ADMIN users are authorized. "
      + "Prefer accountReference and instrumentSymbol in user-facing answers; UUIDs are trace identifiers.")
  public List<RiskExposureSummary> getRiskExposure() {
    if (!caller.hasAnyRole("RISK_MANAGER", "ADMIN")) throw new UnauthorizedDataAccessException();
    return client.exposures(caller).stream().map(exposure -> new RiskExposureSummary(
        exposure.accountId(), accountReference(exposure.accountId()), exposure.instrumentId(),
        instrumentSymbol(exposure.instrumentId()), exposure.netQuantity(), exposure.grossNotional())).toList();
  }

  @Tool(description = "Get actual instrument details by UUID.")
  public InstrumentView getInstrumentDetails(
      @ToolParam(description = "Instrument UUID displayed by TradeCore") String instrumentId) {
    UUID id = uuid(instrumentId, "instrumentId");
    return instruments().stream().filter(item -> item.id().equals(id)).findFirst()
        .orElseThrow(() -> new InvalidToolInputException("Unknown instrumentId"));
  }

  @Tool(description = "Build a deterministic trading summary from live accounts, positions, orders, trades, "
      + "transactions and settlements. The model must not recalculate these totals.")
  public List<TradingSummary> getTradingSummary() {
    List<SettlementView> allSettlements = client.settlements(caller);
    Map<UUID, SettlementView> settlementByTrade = allSettlements.stream()
        .collect(Collectors.toMap(SettlementView::tradeId, Function.identity(), (first, ignored) -> first));
    List<TradingSummary> result = new ArrayList<>();
    for (AccountView account : accounts()) {
      List<PositionView> positions = client.positions(caller, account.id());
      List<OrderView> orders = client.orders(caller, account.id());
      List<TradeView> trades = client.trades(caller, account.id());
      List<TransactionView> transactions = client.transactions(caller, account.id());
      long totalShares = positions.stream().mapToLong(PositionView::quantity).sum();
      long reservedShares = positions.stream().mapToLong(PositionView::reservedQuantity).sum();
      BigDecimal transactionNet = transactions.stream().map(TransactionView::amount)
          .reduce(BigDecimal.ZERO, BigDecimal::add);
      long openOrders = orders.stream().filter(TradeCoreTools::open).count();
      long rejectedOrders = orders.stream().filter(order -> order.status() == OrderStatus.REJECTED).count();
      long settledTrades = trades.stream().filter(trade -> {
        SettlementView settlement = settlementByTrade.get(trade.id());
        return settlement != null && settlement.status() == SettlementStatus.SETTLED;
      }).count();
      result.add(new TradingSummary(account.id(), account.accountNumber(), account.availableCash(),
          account.reservedCash(), totalShares, reservedShares, transactionNet, orders.size(), openOrders,
          rejectedOrders, trades.size(), settledTrades));
    }
    return List.copyOf(result);
  }

  @Tool(description = "Explain how the authenticated user's settled BUY and SELL transactions produced "
      + "the current positions. Returns authoritative acquisition quantities, cash spent, average purchase "
      + "price and trade IDs without counting rejected, cancelled or still-open orders.")
  public List<PortfolioAcquisitionSummary> getPortfolioAcquisitionSummary() {
    List<PortfolioAcquisitionSummary> result = new ArrayList<>();
    for (AccountView account : accounts()) {
      Map<UUID, TradeView> tradesById = client.trades(caller, account.id()).stream()
          .collect(Collectors.toMap(TradeView::id, Function.identity(), (first, ignored) -> first));
      Map<UUID, AcquisitionTotals> totalsByInstrument = new LinkedHashMap<>();
      client.positions(caller, account.id()).forEach(position -> totalsByInstrument
          .computeIfAbsent(position.instrumentId(), ignored -> new AcquisitionTotals())
          .currentShares += position.quantity());

      Set<TransactionKey> processed = new HashSet<>();
      for (TransactionView transaction : client.transactions(caller, account.id())) {
        if (transaction.tradeId() == null || transaction.type() == null) continue;
        boolean purchase = "TRADE_BUY".equals(transaction.type());
        boolean sale = "TRADE_SELL".equals(transaction.type());
        if ((!purchase && !sale)
            || !processed.add(new TransactionKey(transaction.tradeId(), transaction.type()))) continue;
        TradeView trade = tradesById.get(transaction.tradeId());
        if (trade == null) continue;
        AcquisitionTotals totals = totalsByInstrument.computeIfAbsent(
            trade.instrumentId(), ignored -> new AcquisitionTotals());
        if (purchase) {
          totals.boughtShares += transaction.quantity();
          totals.purchaseCost = totals.purchaseCost.add(transaction.amount().abs());
          totals.purchaseTradeIds.add(transaction.tradeId());
        } else {
          totals.soldShares += transaction.quantity();
          totals.saleProceeds = totals.saleProceeds.add(transaction.amount().abs());
          totals.saleTradeIds.add(transaction.tradeId());
        }
      }

      totalsByInstrument.forEach((instrumentId, totals) -> {
        BigDecimal averagePurchasePrice = totals.boughtShares == 0 ? BigDecimal.ZERO
            : totals.purchaseCost.divide(BigDecimal.valueOf(totals.boughtShares), MathContext.DECIMAL64);
        boolean historyExplainsCurrentPosition = totals.currentShares
            == totals.boughtShares - totals.soldShares;
        BigDecimal currentPositionAcquisitionCost = totals.soldShares == 0
            && totals.currentShares == totals.boughtShares ? totals.purchaseCost : null;
        result.add(new PortfolioAcquisitionSummary(account.id(), account.accountNumber(), instrumentId,
            instrumentSymbol(instrumentId), totals.currentShares, totals.boughtShares,
            totals.purchaseCost, averagePurchasePrice, totals.soldShares, totals.saleProceeds,
            currentPositionAcquisitionCost, historyExplainsCurrentPosition,
            List.copyOf(totals.purchaseTradeIds), List.copyOf(totals.saleTradeIds)));
      });
    }
    return List.copyOf(result);
  }

  @Tool(description = "Run deterministic read-only financial consistency checks. Detect orphaned cash, "
      + "unreleased shares, missing reservations and unsettled trades using live service data.")
  public List<AccountConsistencySummary> checkAccountConsistency() {
    List<SettlementView> settlements = client.settlements(caller);
    List<AccountConsistencySummary> reports = new ArrayList<>();
    for (AccountView account : accounts()) {
      ConsistencyReport report = reconciliation.reconcile(account.id(), client.reconciliation(account.id()),
          client.reservations(account.id()), client.orders(caller, account.id()),
          client.trades(caller, account.id()), settlements);
      reports.add(new AccountConsistencySummary(report.accountId(), account.accountNumber(),
          report.consistent(), report.accountReservedCash(), report.liveReservationCash(),
          report.positionReservedShares(), report.liveReservationShares(), report.orphanedCash(),
          report.unreleasedShares(), report.cashReservationDifference(),
          report.shareReservationDifference(), report.orphanedOrderIds(),
          report.openOrdersWithoutReservation(), report.unsettledTradeIds(), report.warnings()));
    }
    return List.copyOf(reports);
  }

  private List<AccountView> accounts() {
    if (authorizedAccounts == null) authorizedAccounts = List.copyOf(client.accounts(caller));
    return authorizedAccounts;
  }

  private List<InstrumentView> instruments() {
    if (activeInstruments == null) activeInstruments = List.copyOf(client.instruments(caller));
    return activeInstruments;
  }

  private List<TradeView> rawAuthorizedTrades() {
    if (authorizedTrades == null) {
      Set<UUID> seen = new HashSet<>();
      authorizedTrades = accounts().stream()
          .flatMap(account -> client.trades(caller, account.id()).stream())
          .filter(trade -> seen.add(trade.id())).toList();
    }
    return authorizedTrades;
  }

  private String accountReference(UUID accountId) {
    String reference = references().stream().filter(account -> account.id().equals(accountId))
        .map(AccountReferenceView::accountNumber).findFirst().orElse(null);
    if (reference != null) return reference;
    return accounts().stream().filter(account -> account.id().equals(accountId))
        .map(AccountView::accountNumber).findFirst().orElse("Unknown account");
  }

  private List<AccountReferenceView> references() {
    if (accountReferences == null) accountReferences = List.copyOf(client.accountReferences(caller));
    return accountReferences;
  }

  private String instrumentSymbol(UUID instrumentId) {
    return instruments().stream().filter(instrument -> instrument.id().equals(instrumentId))
        .map(InstrumentView::symbol).findFirst().orElse("Unknown instrument");
  }

  private OrderSummary orderSummary(OrderView order, String accountReference) {
    return new OrderSummary(order.id(), order.accountId(), accountReference, order.instrumentId(),
        instrumentSymbol(order.instrumentId()), order.side(), order.type(), order.status(),
        order.quantity(), order.filledQuantity(), order.limitPrice(), order.rejectionReason(),
        order.createdAt());
  }

  private TradeSummary tradeSummary(TradeView trade) {
    return new TradeSummary(trade.id(), trade.buyOrderId(), trade.sellOrderId(), trade.instrumentId(),
        instrumentSymbol(trade.instrumentId()), trade.quantity(), trade.price(), trade.executedAt());
  }

  private SettlementSummary settlementSummary(SettlementView settlement, TradeView trade) {
    return new SettlementSummary(settlement.id(), settlement.tradeId(), trade.instrumentId(),
        instrumentSymbol(trade.instrumentId()), settlement.status(), settlement.failureReason(),
        settlement.createdAt());
  }

  private void assertOwned(UUID accountId) {
    if (accounts().stream().noneMatch(account -> account.id().equals(accountId))) {
      throw new UnauthorizedDataAccessException();
    }
  }

  private static UUID uuid(String raw, String field) {
    try {
      return UUID.fromString(raw);
    } catch (RuntimeException exception) {
      throw new InvalidToolInputException(field + " must be a UUID");
    }
  }

  private static boolean open(OrderView order) {
    return order.status() == OrderStatus.ACCEPTED || order.status() == OrderStatus.PARTIALLY_FILLED;
  }

  public record PortfolioPositionSummary(UUID accountId, String accountReference, UUID instrumentId,
                                         String instrumentSymbol, long quantity,
                                         long reservedQuantity) {}

  public record OrderSummary(UUID id, UUID accountId, String accountReference, UUID instrumentId,
                             String instrumentSymbol, Side side, OrderType type, OrderStatus status,
                             long quantity, long filledQuantity, BigDecimal limitPrice,
                             String rejectionReason, Instant createdAt) {}

  public record TradeSummary(UUID id, UUID buyOrderId, UUID sellOrderId, UUID instrumentId,
                             String instrumentSymbol, long quantity, BigDecimal price,
                             Instant executedAt) {}

  public record SettlementSummary(UUID id, UUID tradeId, UUID instrumentId, String instrumentSymbol,
                                  SettlementStatus status, String failureReason, Instant createdAt) {}

  public record RiskExposureSummary(UUID accountId, String accountReference, UUID instrumentId,
                                    String instrumentSymbol, long netQuantity,
                                    BigDecimal grossNotional) {}

  public record AccountConsistencySummary(
      UUID accountId, String accountReference, boolean consistent, BigDecimal accountReservedCash,
      BigDecimal liveReservationCash, long positionReservedShares, long liveReservationShares,
      BigDecimal orphanedCash, long unreleasedShares, BigDecimal cashReservationDifference,
      long shareReservationDifference, List<UUID> orphanedOrderIds,
      List<UUID> openOrdersWithoutReservation, List<UUID> unsettledTradeIds,
      List<String> warnings) {}

  public record TradingSummary(UUID accountId, String accountReference, BigDecimal availableCash,
                               BigDecimal reservedCash, long totalShares, long reservedShares,
                               BigDecimal transactionNet, long totalOrders, long openOrders,
                               long rejectedOrders, long executedTrades, long settledTrades) {}

  public record PortfolioAcquisitionSummary(
      UUID accountId,
      String accountReference,
      UUID instrumentId,
      String instrumentSymbol,
      long currentShares,
      long settledBoughtShares,
      BigDecimal grossPurchaseCost,
      BigDecimal averagePurchasePrice,
      long settledSoldShares,
      BigDecimal saleProceeds,
      BigDecimal currentPositionAcquisitionCost,
      boolean historyExplainsCurrentPosition,
      List<UUID> purchaseTradeIds,
      List<UUID> saleTradeIds) {}

  private record TransactionKey(UUID tradeId, String type) {}

  private static final class AcquisitionTotals {
    private long currentShares;
    private long boughtShares;
    private BigDecimal purchaseCost = BigDecimal.ZERO;
    private long soldShares;
    private BigDecimal saleProceeds = BigDecimal.ZERO;
    private final List<UUID> purchaseTradeIds = new ArrayList<>();
    private final List<UUID> saleTradeIds = new ArrayList<>();
  }
}

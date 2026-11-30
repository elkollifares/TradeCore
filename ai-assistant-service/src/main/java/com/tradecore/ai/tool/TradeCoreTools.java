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
import com.tradecore.common.api.Contracts.OrderView;
import com.tradecore.common.api.Contracts.PositionView;
import com.tradecore.common.api.Contracts.SettlementView;
import com.tradecore.common.api.Contracts.TradeView;
import com.tradecore.common.api.Contracts.TransactionView;
import com.tradecore.common.api.TradingTypes.OrderStatus;
import com.tradecore.common.api.TradingTypes.SettlementStatus;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.math.BigDecimal;
import java.math.MathContext;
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

  @Tool(description = "Get actual portfolio positions for every account owned by the authenticated user.")
  public Map<UUID, List<PositionView>> getPortfolioPositions() {
    return accounts().stream().collect(Collectors.toMap(AccountView::id,
        account -> client.positions(caller, account.id())));
  }

  @Tool(description = "Get actual executed trades for every account owned by the authenticated user.")
  public List<TradeView> getTradeHistory() {
    return authorizedTrades();
  }

  @Tool(description = "Get the authenticated user's order history, including rejection reasons and fill status.")
  public List<OrderView> getOrderHistory() {
    return accounts().stream().flatMap(account -> client.orders(caller, account.id()).stream()).toList();
  }

  @Tool(description = "Get one order by UUID after verifying that it belongs to the authenticated user.")
  public OrderView getOrderDetails(
      @ToolParam(description = "Order UUID displayed by TradeCore") String orderId) {
    OrderView order = client.order(caller, uuid(orderId, "orderId"));
    assertOwned(order.accountId());
    return order;
  }

  @Tool(description = "Get settlement history only for trades belonging to the authenticated user's accounts.")
  public List<SettlementView> getSettlementHistory() {
    Set<UUID> tradeIds = authorizedTrades().stream().map(TradeView::id).collect(Collectors.toSet());
    return client.settlements(caller).stream().filter(item -> tradeIds.contains(item.tradeId())).toList();
  }

  @Tool(description = "Get one settlement by UUID after verifying that its trade belongs to the authenticated user.")
  public SettlementView getSettlementStatus(
      @ToolParam(description = "Settlement UUID displayed by TradeCore") String settlementId) {
    UUID id = uuid(settlementId, "settlementId");
    return getSettlementHistory().stream().filter(item -> item.id().equals(id)).findFirst()
        .orElseThrow(UnauthorizedDataAccessException::new);
  }

  @Tool(description = "Get live risk exposure. Only RISK_MANAGER or ADMIN users are authorized.")
  public List<RiskExposure> getRiskExposure() {
    if (!caller.hasAnyRole("RISK_MANAGER", "ADMIN")) throw new UnauthorizedDataAccessException();
    return client.exposures(caller);
  }

  @Tool(description = "Get actual instrument details by UUID.")
  public InstrumentView getInstrumentDetails(
      @ToolParam(description = "Instrument UUID displayed by TradeCore") String instrumentId) {
    UUID id = uuid(instrumentId, "instrumentId");
    return client.instruments(caller).stream().filter(item -> item.id().equals(id)).findFirst()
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
      result.add(new TradingSummary(account.id(), account.availableCash(), account.reservedCash(),
          totalShares, reservedShares, transactionNet, orders.size(), openOrders,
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
        result.add(new PortfolioAcquisitionSummary(account.id(), instrumentId, totals.currentShares,
            totals.boughtShares, totals.purchaseCost, averagePurchasePrice, totals.soldShares,
            totals.saleProceeds, currentPositionAcquisitionCost, historyExplainsCurrentPosition,
            List.copyOf(totals.purchaseTradeIds), List.copyOf(totals.saleTradeIds)));
      });
    }
    return List.copyOf(result);
  }

  @Tool(description = "Run deterministic read-only financial consistency checks. Detect orphaned cash, "
      + "unreleased shares, missing reservations and unsettled trades using live service data.")
  public List<ConsistencyReport> checkAccountConsistency() {
    List<SettlementView> settlements = client.settlements(caller);
    List<ConsistencyReport> reports = new ArrayList<>();
    for (AccountView account : accounts()) {
      reports.add(reconciliation.reconcile(account.id(), client.reconciliation(account.id()),
          client.reservations(account.id()), client.orders(caller, account.id()),
          client.trades(caller, account.id()), settlements));
    }
    return List.copyOf(reports);
  }

  private List<AccountView> accounts() {
    if (authorizedAccounts == null) authorizedAccounts = List.copyOf(client.accounts(caller));
    return authorizedAccounts;
  }

  private List<TradeView> authorizedTrades() {
    Set<UUID> seen = new HashSet<>();
    return accounts().stream().flatMap(account -> client.trades(caller, account.id()).stream())
        .filter(trade -> seen.add(trade.id())).toList();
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

  public record TradingSummary(UUID accountId, BigDecimal availableCash, BigDecimal reservedCash,
                               long totalShares, long reservedShares, BigDecimal transactionNet,
                               long totalOrders, long openOrders, long rejectedOrders,
                               long executedTrades, long settledTrades) {}

  public record PortfolioAcquisitionSummary(
      UUID accountId,
      UUID instrumentId,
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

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
import java.util.ArrayList;
import java.util.HashSet;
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
}

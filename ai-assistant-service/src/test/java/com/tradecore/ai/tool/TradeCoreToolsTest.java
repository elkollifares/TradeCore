package com.tradecore.ai.tool;

import com.tradecore.ai.api.AssistantContracts.CallerContext;
import com.tradecore.ai.api.AssistantExceptions.UnauthorizedDataAccessException;
import com.tradecore.ai.client.TradeCoreReadClient;
import com.tradecore.ai.client.TradeCoreReadClient.InstrumentView;
import com.tradecore.ai.client.TradeCoreReadClient.RiskExposure;
import com.tradecore.ai.service.FinancialReconciliationService;
import com.tradecore.common.api.Contracts.AccountView;
import com.tradecore.common.api.Contracts.AccountReferenceView;
import com.tradecore.common.api.Contracts.OrderView;
import com.tradecore.common.api.Contracts.PositionView;
import com.tradecore.common.api.Contracts.TradeView;
import com.tradecore.common.api.Contracts.TransactionView;
import com.tradecore.common.api.TradingTypes.OrderStatus;
import com.tradecore.common.api.TradingTypes.OrderType;
import com.tradecore.common.api.TradingTypes.Side;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TradeCoreToolsTest {
  private static final UUID BUYER = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID SELLER = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

  @Test
  void rejectsOrderThatBelongsToAnotherAccount() {
    TradeCoreReadClient client = mock(TradeCoreReadClient.class);
    CallerContext caller = caller(Set.of("ROLE_USER"));
    UUID orderId = UUID.randomUUID();
    when(client.accounts(caller)).thenReturn(List.of(
        new AccountView(BUYER, "DEMO-BUY-001", BigDecimal.TEN, BigDecimal.ZERO)));
    when(client.order(caller, orderId)).thenReturn(new OrderView(orderId, SELLER, UUID.randomUUID(),
        Side.SELL, OrderType.LIMIT, OrderStatus.FILLED, 10, 10, BigDecimal.TEN, null, Instant.now()));
    TradeCoreTools tools = new TradeCoreTools(client, new FinancialReconciliationService(), caller);

    assertThatThrownBy(() -> tools.getOrderDetails(orderId.toString()))
        .isInstanceOf(UnauthorizedDataAccessException.class);
  }

  @Test
  void enforcesRiskRoleBeforeCallingRiskService() {
    TradeCoreReadClient client = mock(TradeCoreReadClient.class);
    TradeCoreTools tools = new TradeCoreTools(client, new FinancialReconciliationService(),
        caller(Set.of("ROLE_USER")));

    assertThatThrownBy(tools::getRiskExposure)
        .isInstanceOf(UnauthorizedDataAccessException.class);
    verifyNoInteractions(client);
  }

  @Test
  void riskManagersCanReadExposure() {
    TradeCoreReadClient client = mock(TradeCoreReadClient.class);
    CallerContext caller = caller(Set.of("ROLE_RISK_MANAGER"));
    UUID instrumentId = UUID.randomUUID();
    List<RiskExposure> exposure = List.of(new RiskExposure(BUYER, instrumentId, 20,
        new BigDecimal("2000")));
    when(client.exposures(caller)).thenReturn(exposure);
    when(client.accounts(caller)).thenReturn(List.of(
        new AccountView(BUYER, "DEMO-BUY-001", BigDecimal.TEN, BigDecimal.ZERO)));
    when(client.accountReferences(caller)).thenReturn(List.of(
        new AccountReferenceView(BUYER, "DEMO-BUY-001")));
    when(client.instruments(caller)).thenReturn(List.of(new InstrumentView(instrumentId, "ACME")));

    assertThat(new TradeCoreTools(client, new FinancialReconciliationService(), caller)
        .getRiskExposure()).singleElement().satisfies(summary -> {
          assertThat(summary.accountId()).isEqualTo(BUYER);
          assertThat(summary.accountReference()).isEqualTo("DEMO-BUY-001");
          assertThat(summary.instrumentId()).isEqualTo(instrumentId);
          assertThat(summary.instrumentSymbol()).isEqualTo("ACME");
          assertThat(summary.netQuantity()).isEqualTo(20);
          assertThat(summary.grossNotional()).isEqualByComparingTo("2000");
        });
  }

  @Test
  void calculatesCurrentPositionAcquisitionCostFromSettledBuyerLedgerEntriesOnly() {
    TradeCoreReadClient client = mock(TradeCoreReadClient.class);
    CallerContext caller = caller(Set.of("ROLE_USER"));
    UUID instrumentId = UUID.randomUUID();
    UUID firstTradeId = UUID.randomUUID();
    UUID secondTradeId = UUID.randomUUID();
    UUID firstBuyOrder = UUID.randomUUID();
    UUID secondBuyOrder = UUID.randomUUID();
    Instant now = Instant.now();
    when(client.accounts(caller)).thenReturn(List.of(
        new AccountView(BUYER, "DEMO-BUY-001", new BigDecimal("997000"), new BigDecimal("1000"))));
    when(client.instruments(caller)).thenReturn(List.of(new InstrumentView(instrumentId, "ACME")));
    when(client.positions(caller, BUYER)).thenReturn(List.of(new PositionView(instrumentId, 20, 0)));
    when(client.trades(caller, BUYER)).thenReturn(List.of(
        new TradeView(firstTradeId, firstBuyOrder, UUID.randomUUID(), instrumentId, 10,
            new BigDecimal("100"), now),
        new TradeView(secondTradeId, secondBuyOrder, UUID.randomUUID(), instrumentId, 10,
            new BigDecimal("100"), now)));
    when(client.transactions(caller, BUYER)).thenReturn(List.of(
        new TransactionView(UUID.randomUUID(), BUYER, firstTradeId, "TRADE_BUY",
            new BigDecimal("-1000"), 10, now),
        new TransactionView(UUID.randomUUID(), BUYER, secondTradeId, "TRADE_BUY",
            new BigDecimal("-1000"), 10, now),
        // A duplicate ledger representation must never double count the same settled trade.
        new TransactionView(UUID.randomUUID(), BUYER, secondTradeId, "TRADE_BUY",
            new BigDecimal("-1000"), 10, now)));

    var summaries = new TradeCoreTools(client, new FinancialReconciliationService(), caller)
        .getPortfolioAcquisitionSummary();

    assertThat(summaries).singleElement().satisfies(summary -> {
      assertThat(summary.accountReference()).isEqualTo("DEMO-BUY-001");
      assertThat(summary.instrumentSymbol()).isEqualTo("ACME");
      assertThat(summary.currentShares()).isEqualTo(20);
      assertThat(summary.settledBoughtShares()).isEqualTo(20);
      assertThat(summary.grossPurchaseCost()).isEqualByComparingTo("2000");
      assertThat(summary.currentPositionAcquisitionCost()).isEqualByComparingTo("2000");
      assertThat(summary.averagePurchasePrice()).isEqualByComparingTo("100");
      assertThat(summary.historyExplainsCurrentPosition()).isTrue();
      assertThat(summary.purchaseTradeIds()).containsExactly(firstTradeId, secondTradeId);
    });
  }

  @Test
  void exposesOnlyDocumentedReadOnlyTools() {
    Set<String> toolNames = Arrays.stream(TradeCoreTools.class.getDeclaredMethods())
        .filter(method -> method.isAnnotationPresent(Tool.class)).map(method -> method.getName())
        .collect(Collectors.toSet());

    assertThat(toolNames).containsExactlyInAnyOrder("getAccountBalance", "getPortfolioPositions",
        "getTradeHistory", "getOrderHistory", "getOrderDetails", "getSettlementHistory", "getSettlementStatus",
        "getRiskExposure", "getInstrumentDetails", "getTradingSummary",
        "getPortfolioAcquisitionSummary", "checkAccountConsistency");
    assertThat(toolNames).noneMatch(name -> name.matches("(?i).*(submit|cancel|modify|release|execute).*"));
  }

  private static CallerContext caller(Set<String> roles) {
    return new CallerContext("buyer", "Bearer test", roles);
  }
}

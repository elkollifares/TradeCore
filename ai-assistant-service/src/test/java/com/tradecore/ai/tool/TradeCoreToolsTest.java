package com.tradecore.ai.tool;

import com.tradecore.ai.api.AssistantContracts.CallerContext;
import com.tradecore.ai.api.AssistantExceptions.UnauthorizedDataAccessException;
import com.tradecore.ai.client.TradeCoreReadClient;
import com.tradecore.ai.client.TradeCoreReadClient.RiskExposure;
import com.tradecore.ai.service.FinancialReconciliationService;
import com.tradecore.common.api.Contracts.AccountView;
import com.tradecore.common.api.Contracts.OrderView;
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
    List<RiskExposure> exposure = List.of(new RiskExposure(BUYER, UUID.randomUUID(), 20,
        new BigDecimal("2000")));
    when(client.exposures(caller)).thenReturn(exposure);

    assertThat(new TradeCoreTools(client, new FinancialReconciliationService(), caller)
        .getRiskExposure()).isEqualTo(exposure);
  }

  @Test
  void exposesOnlyDocumentedReadOnlyTools() {
    Set<String> toolNames = Arrays.stream(TradeCoreTools.class.getDeclaredMethods())
        .filter(method -> method.isAnnotationPresent(Tool.class)).map(method -> method.getName())
        .collect(Collectors.toSet());

    assertThat(toolNames).containsExactlyInAnyOrder("getAccountBalance", "getPortfolioPositions",
        "getTradeHistory", "getOrderHistory", "getOrderDetails", "getSettlementHistory", "getSettlementStatus",
        "getRiskExposure", "getInstrumentDetails", "getTradingSummary", "checkAccountConsistency");
    assertThat(toolNames).noneMatch(name -> name.matches("(?i).*(submit|cancel|modify|release|execute).*"));
  }

  private static CallerContext caller(Set<String> roles) {
    return new CallerContext("buyer", "Bearer test", roles);
  }
}

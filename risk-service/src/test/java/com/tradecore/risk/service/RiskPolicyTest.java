package com.tradecore.risk.service;

import com.tradecore.common.api.Contracts.RiskCheckRequest;
import com.tradecore.common.api.TradingTypes.Side;
import com.tradecore.risk.domain.RiskEntities.RiskLimit;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RiskPolicyTest {
  private final RiskLimit limit = new RiskLimit(UUID.randomUUID(), 100,
      new BigDecimal("10000"), new BigDecimal("20000"), new BigDecimal("15000"));

  @Test
  void approvesOrderWithinAllLimits() {
    var result = RiskPolicy.assess(limit, request(Side.BUY, 10, "100", "5000", 0));
    assertThat(result.approved()).isTrue();
    assertThat(result.projectedAccountExposure()).isEqualByComparingTo("1000.0000");
  }

  @Test
  void rejectsInsufficientCashAndPosition() {
    assertThat(RiskPolicy.assess(limit, request(Side.BUY, 10, "100", "999", 0)).reason())
        .isEqualTo("INSUFFICIENT_CASH");
    assertThat(RiskPolicy.assess(limit, request(Side.SELL, 10, "100", "0", 9)).reason())
        .isEqualTo("INSUFFICIENT_POSITION");
  }

  @Test
  void enforcesQuantityBeforeDownstreamFinancialChecks() {
    assertThat(RiskPolicy.assess(limit, request(Side.BUY, 101, "1", "1000", 0)).reason())
        .isEqualTo("MAX_ORDER_QUANTITY");
  }

  private static RiskCheckRequest request(
      Side side, long quantity, String price, String availableCash, long availablePosition) {
    return new RiskCheckRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), side,
        quantity, new BigDecimal(price), new BigDecimal(availableCash), BigDecimal.ZERO,
        availablePosition, availablePosition, "test-correlation");
  }
}

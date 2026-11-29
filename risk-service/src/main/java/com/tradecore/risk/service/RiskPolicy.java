package com.tradecore.risk.service;

import com.tradecore.common.api.Contracts.RiskCheckRequest;
import com.tradecore.common.api.TradingTypes.Side;
import com.tradecore.risk.domain.RiskEntities.RiskLimit;

import java.math.BigDecimal;

import static com.tradecore.risk.domain.RiskEntities.money;

public final class RiskPolicy {
  private RiskPolicy() {}

  public static Assessment assess(RiskLimit limit, RiskCheckRequest request) {
    BigDecimal orderValue = money(request.valuationPrice().multiply(BigDecimal.valueOf(request.quantity())));
    BigDecimal accountExposure = money(request.reservedCash().add(orderValue));
    long projectedPosition = request.totalPosition()
        + (request.side() == Side.BUY ? request.quantity() : 0);
    BigDecimal instrumentExposure = money(
        request.valuationPrice().multiply(BigDecimal.valueOf(projectedPosition)));

    String reason = null;
    if (limit == null) reason = "NO_RISK_LIMIT";
    else if (request.quantity() > limit.maxQuantity()) reason = "MAX_ORDER_QUANTITY";
    else if (orderValue.compareTo(limit.maxOrderValue()) > 0) reason = "MAX_ORDER_VALUE";
    else if (accountExposure.compareTo(limit.maxAccount()) > 0) reason = "MAX_ACCOUNT_EXPOSURE";
    else if (request.side() == Side.BUY && instrumentExposure.compareTo(limit.maxInstrument()) > 0)
      reason = "MAX_INSTRUMENT_EXPOSURE";
    else if (request.side() == Side.BUY && request.availableCash().compareTo(orderValue) < 0)
      reason = "INSUFFICIENT_CASH";
    else if (request.side() == Side.SELL && request.availablePosition() < request.quantity())
      reason = "INSUFFICIENT_POSITION";

    return new Assessment(reason == null, reason, accountExposure, instrumentExposure);
  }

  public record Assessment(
      boolean approved,
      String reason,
      BigDecimal projectedAccountExposure,
      BigDecimal projectedInstrumentExposure) {}
}

package com.tradecore.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {
  public static final int SCALE = 4;
  public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
  private Money() {}
  public static BigDecimal amount(BigDecimal value) {
    if (value == null) throw new IllegalArgumentException("Amount is required");
    return value.setScale(SCALE, ROUNDING);
  }
  public static BigDecimal multiply(BigDecimal price, long quantity) {
    return amount(price.multiply(BigDecimal.valueOf(quantity)));
  }
}

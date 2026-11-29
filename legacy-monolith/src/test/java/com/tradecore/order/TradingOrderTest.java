package com.tradecore.order;

import com.tradecore.domain.*; import org.junit.jupiter.api.Test; import java.math.BigDecimal; import java.util.UUID; import static org.assertj.core.api.Assertions.*;

class TradingOrderTest {
  @Test void lifecycleSupportsPartialAndCompleteFills(){TradingOrder order=new TradingOrder(UUID.randomUUID(),UUID.randomUUID(),Types.Side.BUY,Types.OrderType.LIMIT,10,new BigDecimal("12.34"),"key");order.accept();order.fill(4);assertThat(order.getStatus()).isEqualTo(Types.OrderStatus.PARTIALLY_FILLED);assertThat(order.remaining()).isEqualTo(6);order.fill(6);assertThat(order.getStatus()).isEqualTo(Types.OrderStatus.FILLED);assertThatThrownBy(order::cancel).isInstanceOf(IllegalStateException.class);}
  @Test void rejectsOverfill(){TradingOrder order=new TradingOrder(UUID.randomUUID(),UUID.randomUUID(),Types.Side.SELL,Types.OrderType.LIMIT,2,BigDecimal.ONE,"key");order.accept();assertThatThrownBy(()->order.fill(3)).isInstanceOf(IllegalArgumentException.class);}
}

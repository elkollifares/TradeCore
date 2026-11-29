package com.tradecore.trading;

import com.tradecore.domain.Types; import org.junit.jupiter.api.Test; import java.math.BigDecimal; import java.util.UUID; import static org.assertj.core.api.Assertions.*;

class OrderBookTest {
  @Test void limitOrdersCrossAtRestingOrderPrice(){OrderBook.Entry buy=new OrderBook.Entry(UUID.randomUUID(),UUID.randomUUID(),Types.Side.BUY,Types.OrderType.LIMIT,new BigDecimal("101"),1,10);OrderBook.Entry sell=new OrderBook.Entry(UUID.randomUUID(),UUID.randomUUID(),Types.Side.SELL,Types.OrderType.LIMIT,new BigDecimal("99"),2,5);assertThat(OrderBook.crosses(buy,sell)).isTrue();assertThat(OrderBook.executionPrice(buy,sell)).isEqualByComparingTo("101");}
  @Test void marketToMarketDoesNotCrossWithoutPriceDiscovery(){OrderBook.Entry buy=new OrderBook.Entry(UUID.randomUUID(),UUID.randomUUID(),Types.Side.BUY,Types.OrderType.MARKET,null,1,1);OrderBook.Entry sell=new OrderBook.Entry(UUID.randomUUID(),UUID.randomUUID(),Types.Side.SELL,Types.OrderType.MARKET,null,2,1);assertThat(OrderBook.crosses(buy,sell)).isFalse();}
}

package com.tradecore.trading.engine;

import com.tradecore.common.api.TradingTypes.OrderType;
import com.tradecore.common.api.TradingTypes.Side;
import com.tradecore.trading.domain.TradingEntities.Order;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OrderBookTest {
  private static final UUID INSTRUMENT = UUID.randomUUID();

  @Test
  void appliesPriceTimePriorityAndRestingOrderPrice() {
    OrderBook book = new OrderBook();
    Order olderSell = live(Side.SELL, OrderType.LIMIT, "100.00", UUID.randomUUID(), 10);
    Order newerSell = live(Side.SELL, OrderType.LIMIT, "100.00", UUID.randomUUID(), 10);
    Order buy = live(Side.BUY, OrderType.LIMIT, "101.00", UUID.randomUUID(), 5);
    book.add(olderSell);
    book.add(newerSell);
    book.add(buy);

    OrderBook.Match match = book.next().orElseThrow();

    assertThat(match.sell().orderId()).isEqualTo(olderSell.id());
    assertThat(match.quantity()).isEqualTo(5);
    assertThat(match.price()).isEqualByComparingTo("100.0000");
  }

  @Test
  void marketOrderCrossesLimitButTwoMarketOrdersDoNot() {
    OrderBook.Entry marketBuy = entry(Side.BUY, OrderType.MARKET, null, 1);
    OrderBook.Entry marketSell = entry(Side.SELL, OrderType.MARKET, null, 2);
    OrderBook.Entry limitSell = entry(Side.SELL, OrderType.LIMIT, "99", 3);

    assertThat(OrderBook.crosses(marketBuy, limitSell)).isTrue();
    assertThat(OrderBook.price(marketBuy, limitSell)).isEqualByComparingTo("99");
    assertThat(OrderBook.crosses(marketBuy, marketSell)).isFalse();
  }

  @Test
  void preventsSelfMatching() {
    UUID account = UUID.randomUUID();
    OrderBook book = new OrderBook();
    book.add(live(Side.BUY, OrderType.LIMIT, "101", account, 5));
    book.add(live(Side.SELL, OrderType.LIMIT, "100", account, 5));

    assertThat(book.next()).isEmpty();
  }

  private static Order live(Side side, OrderType type, String price, UUID account, long quantity) {
    Order order = new Order(UUID.randomUUID(), account, INSTRUMENT, side, type, quantity,
        price == null ? BigDecimal.ONE : new BigDecimal(price), UUID.randomUUID().toString());
    order.riskPending();
    order.reservationPending();
    order.accept();
    return order;
  }

  private static OrderBook.Entry entry(Side side, OrderType type, String price, long sequence) {
    return new OrderBook.Entry(UUID.randomUUID(), UUID.randomUUID(), side, type,
        price == null ? null : new BigDecimal(price), sequence, 10);
  }
}

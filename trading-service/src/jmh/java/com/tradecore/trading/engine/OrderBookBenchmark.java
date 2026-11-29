package com.tradecore.trading.engine;

import com.tradecore.common.api.TradingTypes.OrderType;
import com.tradecore.common.api.TradingTypes.Side;
import com.tradecore.trading.domain.TradingEntities.Order;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode({Mode.Throughput, Mode.SampleTime})
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
public class OrderBookBenchmark {
  private OrderBook book;

  @Setup(Level.Invocation)
  public void setup() {
    book = new OrderBook();
    book.add(order(Side.SELL, "100.00"));
    book.add(order(Side.BUY, "101.00"));
  }

  @Benchmark
  public long matchAndApply() {
    OrderBook.Match match = book.next().orElseThrow();
    book.apply(match);
    return match.quantity();
  }

  private static Order order(Side side, String price) {
    Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), side,
        OrderType.LIMIT, 100, new BigDecimal(price), UUID.randomUUID().toString());
    order.riskPending();
    order.reservationPending();
    order.accept();
    return order;
  }
}

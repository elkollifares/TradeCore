package com.tradecore.benchmark;

import com.tradecore.domain.Money; import org.openjdk.jmh.annotations.*; import java.math.BigDecimal; import java.util.concurrent.TimeUnit;

@BenchmarkMode({Mode.Throughput,Mode.SampleTime}) @OutputTimeUnit(TimeUnit.MICROSECONDS) @Warmup(iterations=3,time=1) @Measurement(iterations=5,time=1) @Fork(2) @State(Scope.Thread)
public class FinancialBenchmark {
  private BigDecimal price;
  @Setup public void setup(){price=new BigDecimal("123.4567");}
  @Benchmark public BigDecimal calculateNotional(){return Money.multiply(price,1_000);}
}

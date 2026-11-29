package com.tradecore.integration;

import com.tradecore.api.ApiModels; import com.tradecore.domain.*; import com.tradecore.order.OrderService; import org.junit.jupiter.api.Test; import org.springframework.beans.factory.annotation.Autowired; import org.springframework.boot.test.context.SpringBootTest; import org.springframework.test.context.ActiveProfiles; import java.math.BigDecimal; import java.util.*; import java.util.concurrent.*; import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties={"tradecore.outbox.enabled=false","spring.kafka.listener.auto-startup=false"}) @ActiveProfiles("demo")
class ConcurrentSubmissionTest {
  @Autowired OrderService orders; @Autowired AccountRepository accounts; @Autowired InstrumentRepository instruments;
  @Test void simultaneousDuplicateSubmissionReservesCashOnce()throws Exception{Account buyer=accounts.findAll().stream().filter(a->a.getAccountNumber().startsWith("DEMO-BUY")).findFirst().orElseThrow();Instrument instrument=instruments.findBySymbol("ACME").orElseThrow();BigDecimal before=buyer.getAvailableCash();ExecutorService pool=Executors.newFixedThreadPool(8);try{List<Callable<UUID>> tasks=new ArrayList<>();for(int i=0;i<16;i++)tasks.add(()->orders.submit(new ApiModels.OrderRequest(buyer.getId(),instrument.getId(),Types.Side.BUY,Types.OrderType.LIMIT,2,new BigDecimal("50"),"concurrent-same-key")).getId());Set<UUID> ids=new HashSet<>();for(Future<UUID> future:pool.invokeAll(tasks))ids.add(future.get());assertThat(ids).hasSize(1);Account after=accounts.findById(buyer.getId()).orElseThrow();assertThat(before.subtract(after.getAvailableCash())).isEqualByComparingTo("100.0000");}finally{pool.shutdown();assertThat(pool.awaitTermination(5,TimeUnit.SECONDS)).isTrue();}}
}

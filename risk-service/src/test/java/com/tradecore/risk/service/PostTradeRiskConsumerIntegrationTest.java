package com.tradecore.risk.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradecore.common.events.PlatformEvents.TradeExecuted;
import com.tradecore.risk.domain.RiskEntities.Exposure;
import com.tradecore.risk.domain.RiskEntities.ProcessedEvent;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestExecutionListeners(
    listeners = DependencyInjectionTestExecutionListener.class,
    mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class PostTradeRiskConsumerIntegrationTest {
  private static final UUID BUYER = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID SELLER = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
  private static final UUID INSTRUMENT = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID EVENT = UUID.fromString("55555555-5555-5555-5555-555555555555");

  @Autowired private PostTradeRiskConsumer consumer;
  @Autowired private ObjectMapper json;
  @Autowired private TransactionTemplate transactions;
  @PersistenceContext private EntityManager entityManager;

  @Test
  void updatesPostTradeExposureOnceForARepeatedEvent() throws Exception {
    TradeExecuted event = new TradeExecuted(EVENT, "correlation", UUID.randomUUID(),
        UUID.randomUUID(), UUID.randomUUID(), BUYER, SELLER, INSTRUMENT, 10,
        new BigDecimal("100"), true, true, Instant.now());
    String payload = json.writeValueAsString(event);

    consumer.receive(payload);
    consumer.receive(payload);

    transactions.executeWithoutResult(status -> {
      assertExposure(BUYER, 10, "1000.0000");
      assertExposure(SELLER, -10, "1000.0000");
      assertThat(entityManager.createQuery("select count(e) from ProcessedEvent e", Long.class)
          .getSingleResult()).isEqualTo(1);
      assertThat(entityManager.find(ProcessedEvent.class, EVENT)).isNotNull();
    });
  }

  private void assertExposure(UUID accountId, long quantity, String grossNotional) {
    Exposure exposure = entityManager.createQuery(
        "select e from Exposure e where e.accountId=:account and e.instrumentId=:instrument",
        Exposure.class).setParameter("account", accountId).setParameter("instrument", INSTRUMENT)
        .getSingleResult();
    assertThat(exposure.quantity()).isEqualTo(quantity);
    assertThat(exposure.gross()).isEqualByComparingTo(grossNotional);
  }
}

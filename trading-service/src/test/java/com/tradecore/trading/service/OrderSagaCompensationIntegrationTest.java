package com.tradecore.trading.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradecore.common.api.Contracts.AccountSnapshot;
import com.tradecore.common.api.Contracts.ReleaseReservationRequest;
import com.tradecore.common.api.Contracts.RiskDecision;
import com.tradecore.common.api.Contracts.SubmitOrderRequest;
import com.tradecore.common.api.TradingTypes.OrderStatus;
import com.tradecore.common.api.TradingTypes.OrderType;
import com.tradecore.common.api.TradingTypes.Side;
import com.tradecore.common.events.PlatformEvents.ReservationReleaseRequested;
import com.tradecore.trading.client.DownstreamClients.Accounts;
import com.tradecore.trading.client.DownstreamClients.DownstreamUnavailable;
import com.tradecore.trading.client.DownstreamClients.Risks;
import com.tradecore.trading.domain.TradingEntities.Outbox;
import com.tradecore.trading.engine.MatchingEngine;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class OrderSagaCompensationIntegrationTest {
  private static final UUID ACCOUNT = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID INSTRUMENT = UUID.fromString("11111111-1111-1111-1111-111111111111");

  @Autowired private OrderSagaService orders;
  @Autowired private ObjectMapper json;
  @Autowired private TransactionTemplate transactions;
  @PersistenceContext private EntityManager entityManager;
  @MockitoBean private Accounts accounts;
  @MockitoBean private Risks risks;
  @MockitoBean private MatchingEngine engine;

  @BeforeEach
  void prepareApprovedOrderWithAmbiguousReservationOutcome() {
    transactions.executeWithoutResult(status -> {
      entityManager.createQuery("delete from Outbox").executeUpdate();
      entityManager.createQuery("delete from Order").executeUpdate();
    });
    when(accounts.snapshot(ACCOUNT, INSTRUMENT)).thenReturn(new AccountSnapshot(
        ACCOUNT, "buyer", new BigDecimal("10000"), BigDecimal.ZERO, 0, 0, 0));
    when(risks.validate(any())).thenReturn(new RiskDecision(UUID.randomUUID(), true, null,
        new BigDecimal("1000"), new BigDecimal("1000"), Instant.now()));
    when(accounts.reserve(any())).thenThrow(new DownstreamUnavailable(
        "accounts", new TimeoutException("reservation response timed out")));
  }

  @Test
  void rejectedOrderAlwaysGetsImmediateAndDurableReservationCompensation() throws Exception {
    var rejected = submit("timeout-release-success");

    assertThat(rejected.status()).isEqualTo(OrderStatus.REJECTED);
    assertThat(rejected.rejectionReason()).isEqualTo("RESERVATION_REJECTED");
    verify(accounts).release(argThat(request -> request.orderId().equals(rejected.id())
        && request.reason().equals("RESERVATION_REJECTED")));
    assertDurableRelease(rejected.id());
  }

  @Test
  void durableCompensationRemainsWhenImmediateReleaseAlsoFails() throws Exception {
    doThrow(new DownstreamUnavailable("accounts", new TimeoutException("release timed out")))
        .when(accounts).release(any());

    var rejected = submit("timeout-release-failure");

    assertThat(rejected.status()).isEqualTo(OrderStatus.REJECTED);
    assertDurableRelease(rejected.id());
  }

  private com.tradecore.common.api.Contracts.OrderView submit(String idempotencyKey) {
    return orders.submit(new SubmitOrderRequest(ACCOUNT, INSTRUMENT, Side.BUY, OrderType.LIMIT,
        10, new BigDecimal("100"), idempotencyKey), "buyer", "test-correlation");
  }

  private void assertDurableRelease(UUID orderId) throws Exception {
    transactions.executeWithoutResult(status -> {
      Outbox outbox = entityManager.createQuery(
          "select o from Outbox o where o.eventType=:type", Outbox.class)
          .setParameter("type", "ReservationReleaseRequested").getSingleResult();
      assertThat(outbox.type()).isEqualTo("ReservationReleaseRequested");
      try {
        ReservationReleaseRequested event = json.readValue(
            outbox.payload(), ReservationReleaseRequested.class);
        assertThat(event.orderId()).isEqualTo(orderId);
        assertThat(event.reason()).isEqualTo("RESERVATION_REJECTED");
      } catch (Exception exception) {
        throw new AssertionError(exception);
      }
    });
  }
}

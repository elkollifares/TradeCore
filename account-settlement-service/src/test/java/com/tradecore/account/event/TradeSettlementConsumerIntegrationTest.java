package com.tradecore.account.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradecore.account.domain.AccountEntities.Account;
import com.tradecore.account.domain.AccountEntities.Outbox;
import com.tradecore.account.domain.AccountEntities.Position;
import com.tradecore.account.domain.AccountEntities.ProcessedEvent;
import com.tradecore.account.domain.AccountEntities.Reservation;
import com.tradecore.account.domain.AccountEntities.Settlement;
import com.tradecore.account.domain.AccountEntities.TransactionRecord;
import com.tradecore.common.api.TradingTypes.ReservationStatus;
import com.tradecore.common.api.TradingTypes.SettlementStatus;
import com.tradecore.common.api.TradingTypes.Side;
import com.tradecore.common.events.PlatformEvents.TradeExecuted;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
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
class TradeSettlementConsumerIntegrationTest {
  private static final UUID BUYER = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID SELLER = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
  private static final UUID INSTRUMENT = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID BUY_ORDER = UUID.fromString("22222222-2222-2222-2222-222222222222");
  private static final UUID SELL_ORDER = UUID.fromString("33333333-3333-3333-3333-333333333333");
  private static final UUID TRADE = UUID.fromString("44444444-4444-4444-4444-444444444444");
  private static final UUID EVENT = UUID.fromString("55555555-5555-5555-5555-555555555555");

  @Autowired private TradeSettlementConsumer consumer;
  @Autowired private ObjectMapper json;
  @Autowired private TransactionTemplate transactions;
  @PersistenceContext private EntityManager entityManager;

  @BeforeEach
  void seedReservedTrade() {
    transactions.executeWithoutResult(status -> {
      Account buyer = new Account(BUYER, "BUY-TEST", "buyer", new BigDecimal("10000"));
      buyer.reserve(new BigDecimal("1200"));
      Account seller = new Account(SELLER, "SELL-TEST", "seller", new BigDecimal("500"));
      Position buyerPosition = new Position(BUYER, INSTRUMENT, 0);
      Position sellerPosition = new Position(SELLER, INSTRUMENT, 100);
      sellerPosition.reserve(10);
      entityManager.persist(buyer);
      entityManager.persist(seller);
      entityManager.persist(buyerPosition);
      entityManager.persist(sellerPosition);
      entityManager.persist(new Reservation(UUID.randomUUID(), BUY_ORDER, BUYER, INSTRUMENT,
          Side.BUY, 10, new BigDecimal("1200")));
      entityManager.persist(new Reservation(UUID.randomUUID(), SELL_ORDER, SELLER, INSTRUMENT,
          Side.SELL, 10, BigDecimal.ZERO));
    });
  }

  @Test
  void settlesAtomicallyAndIgnoresARepeatedEvent() throws Exception {
    TradeExecuted event = new TradeExecuted(EVENT, "correlation", TRADE, BUY_ORDER, SELL_ORDER,
        BUYER, SELLER, INSTRUMENT, 10, new BigDecimal("100"), true, true, Instant.now());
    String payload = json.writeValueAsString(event);

    consumer.receive(payload);
    consumer.receive(payload);

    transactions.executeWithoutResult(status -> {
      Account buyer = entityManager.find(Account.class, BUYER);
      Account seller = entityManager.find(Account.class, SELLER);
      assertThat(buyer.available()).isEqualByComparingTo("9000.0000");
      assertThat(buyer.reserved()).isZero();
      assertThat(seller.available()).isEqualByComparingTo("1500.0000");

      assertPosition(BUYER, 10, 0);
      assertPosition(SELLER, 90, 0);
      assertReservation(BUY_ORDER);
      assertReservation(SELL_ORDER);

      Settlement settlement = entityManager.createQuery(
          "select s from Settlement s where s.tradeId=:trade", Settlement.class)
          .setParameter("trade", TRADE).getSingleResult();
      assertThat(settlement.status()).isEqualTo(SettlementStatus.SETTLED);
      assertThat(count(TransactionRecord.class)).isEqualTo(2);
      assertThat(count(ProcessedEvent.class)).isEqualTo(1);
      assertThat(count(Outbox.class)).isEqualTo(1);
    });
  }

  private void assertPosition(UUID accountId, long quantity, long reserved) {
    Position position = entityManager.createQuery(
        "select p from Position p where p.accountId=:account and p.instrumentId=:instrument",
        Position.class).setParameter("account", accountId).setParameter("instrument", INSTRUMENT)
        .getSingleResult();
    assertThat(position.quantity()).isEqualTo(quantity);
    assertThat(position.reserved()).isEqualTo(reserved);
  }

  private void assertReservation(UUID orderId) {
    Reservation reservation = entityManager.createQuery(
        "select r from Reservation r where r.orderId=:order", Reservation.class)
        .setParameter("order", orderId).getSingleResult();
    assertThat(reservation.remainingQuantity()).isZero();
    assertThat(reservation.remainingCash()).isZero();
    assertThat(reservation.status()).isEqualTo(ReservationStatus.CONSUMED);
  }

  private long count(Class<?> entityType) {
    return entityManager.createQuery("select count(e) from " + entityType.getSimpleName() + " e",
        Long.class).getSingleResult();
  }
}

package com.tradecore.ai.service;

import com.tradecore.common.api.Contracts.OrderView;
import com.tradecore.common.api.Contracts.ReconciliationView;
import com.tradecore.common.api.Contracts.ReservationView;
import com.tradecore.common.api.TradingTypes.OrderStatus;
import com.tradecore.common.api.TradingTypes.OrderType;
import com.tradecore.common.api.TradingTypes.ReservationStatus;
import com.tradecore.common.api.TradingTypes.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FinancialReconciliationServiceTest {
  private static final UUID ACCOUNT = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID INSTRUMENT = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private final FinancialReconciliationService service = new FinancialReconciliationService();

  @Test
  void detectsReservationLeftBehindByRejectedOrder() {
    UUID orderId = UUID.randomUUID();
    OrderView rejected = order(orderId, OrderStatus.REJECTED);
    ReservationView reservation = new ReservationView(orderId, INSTRUMENT, Side.BUY, 10,
        new BigDecimal("1000.0000"), ReservationStatus.ACTIVE);
    ReconciliationView aggregate = new ReconciliationView(true, new BigDecimal("1000.0000"),
        new BigDecimal("1000.0000"), 0, 0);

    var report = service.reconcile(ACCOUNT, aggregate, List.of(reservation), List.of(rejected),
        List.of(), List.of());

    assertThat(report.consistent()).isFalse();
    assertThat(report.orphanedCash()).isEqualByComparingTo("1000.0000");
    assertThat(report.orphanedOrderIds()).containsExactly(orderId);
  }

  @Test
  void acceptsBalancedOpenReservation() {
    UUID orderId = UUID.randomUUID();
    OrderView accepted = order(orderId, OrderStatus.ACCEPTED);
    ReservationView reservation = new ReservationView(orderId, INSTRUMENT, Side.BUY, 10,
        new BigDecimal("1000.0000"), ReservationStatus.ACTIVE);
    ReconciliationView aggregate = new ReconciliationView(true, new BigDecimal("1000.0000"),
        new BigDecimal("1000.0000"), 0, 0);

    var report = service.reconcile(ACCOUNT, aggregate, List.of(reservation), List.of(accepted),
        List.of(), List.of());

    assertThat(report.consistent()).isTrue();
    assertThat(report.warnings()).isEmpty();
  }

  private static OrderView order(UUID id, OrderStatus status) {
    return new OrderView(id, ACCOUNT, INSTRUMENT, Side.BUY, OrderType.LIMIT, status, 10, 0,
        new BigDecimal("100"), status == OrderStatus.REJECTED ? "RESERVATION_REJECTED" : null,
        Instant.now());
  }
}

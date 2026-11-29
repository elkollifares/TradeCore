package com.tradecore.account.domain;

import com.tradecore.account.domain.AccountEntities.Account;
import com.tradecore.account.domain.AccountEntities.Position;
import com.tradecore.account.domain.AccountEntities.Reservation;
import com.tradecore.common.api.TradingTypes.ReservationStatus;
import com.tradecore.common.api.TradingTypes.Side;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FinancialInvariantTest {
  @Test
  void cashReservationMovesFundsWithoutChangingTotalCash() {
    Account account = new Account("A-1", "buyer", new BigDecimal("1000"));
    account.reserve(new BigDecimal("250"));

    assertThat(account.available()).isEqualByComparingTo("750.0000");
    assertThat(account.reserved()).isEqualByComparingTo("250.0000");
    assertThat(account.available().add(account.reserved())).isEqualByComparingTo("1000.0000");

    account.release(new BigDecimal("250"));
    assertThat(account.available()).isEqualByComparingTo("1000.0000");
    assertThat(account.reserved()).isZero();
  }

  @Test
  void cannotReserveCashOrInventoryTwice() {
    Account account = new Account("A-1", "buyer", new BigDecimal("100"));
    Position position = new Position(UUID.randomUUID(), UUID.randomUUID(), 10);

    assertThatThrownBy(() -> account.reserve(new BigDecimal("101")))
        .hasMessage("INSUFFICIENT_CASH");
    position.reserve(10);
    assertThatThrownBy(() -> position.reserve(1)).hasMessage("INSUFFICIENT_POSITION");
  }

  @Test
  void partialReservationConsumptionCannotExceedReservedAmount() {
    Reservation reservation = new Reservation(UUID.randomUUID(), UUID.randomUUID(),
        UUID.randomUUID(), UUID.randomUUID(), Side.BUY, 10, new BigDecimal("1000"));

    reservation.consume(4, new BigDecimal("400"));
    assertThat(reservation.remainingQuantity()).isEqualTo(6);
    assertThat(reservation.remainingCash()).isEqualByComparingTo("600.0000");
    assertThat(reservation.status()).isEqualTo(ReservationStatus.PARTIALLY_CONSUMED);
    assertThatThrownBy(() -> reservation.consume(7, new BigDecimal("700")))
        .hasMessage("RESERVATION_INVARIANT");
  }
}

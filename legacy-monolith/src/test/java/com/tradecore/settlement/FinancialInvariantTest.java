package com.tradecore.settlement;

import com.tradecore.domain.*; import org.junit.jupiter.api.Test; import java.math.BigDecimal; import java.util.UUID; import static org.assertj.core.api.Assertions.*;

class FinancialInvariantTest {
  @Test void cashCannotBecomeNegative(){Account account=new Account("A",UUID.randomUUID(),new BigDecimal("100"));account.reserve(new BigDecimal("75"));assertThat(account.getAvailableCash()).isEqualByComparingTo("25.0000");assertThatThrownBy(()->account.reserve(new BigDecimal("26"))).isInstanceOf(IllegalStateException.class);account.debitReserved(new BigDecimal("50"));account.release(new BigDecimal("25"));assertThat(account.getReservedCash()).isZero();}
  @Test void positionReservationsPreventOverselling(){Position position=new Position(UUID.randomUUID(),UUID.randomUUID(),10);position.reserve(8);assertThatThrownBy(()->position.reserve(3)).isInstanceOf(IllegalStateException.class);position.settleSale(8);assertThat(position.getQuantity()).isEqualTo(2);assertThat(position.getReservedQuantity()).isZero();}
  @Test void moneyUsesBankersRounding(){assertThat(Money.amount(new BigDecimal("1.23445"))).isEqualByComparingTo("1.2344");assertThat(Money.amount(new BigDecimal("1.23455"))).isEqualByComparingTo("1.2346");}
}

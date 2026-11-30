package com.tradecore.account.service;

import com.tradecore.account.domain.AccountEntities.Account;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(FinancialService.class)
class AccountReferenceQueryTest {
  @Autowired FinancialService service;
  @Autowired EntityManager entityManager;

  @Test
  void returnsOwnedReferencesToTradersAndAllReferencesToRiskManagers() {
    entityManager.persist(new Account("DEMO-BUY-001", "buyer", new BigDecimal("1000")));
    entityManager.persist(new Account("DEMO-SELL-001", "seller", new BigDecimal("1000")));
    entityManager.flush();

    assertThat(service.accountReferences("buyer", false))
        .extracting(reference -> reference.accountNumber())
        .containsExactly("DEMO-BUY-001");
    assertThat(service.accountReferences("admin", true))
        .extracting(reference -> reference.accountNumber())
        .containsExactly("DEMO-BUY-001", "DEMO-SELL-001");
  }
}

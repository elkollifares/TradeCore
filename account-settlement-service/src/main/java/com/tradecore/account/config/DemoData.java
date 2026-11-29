package com.tradecore.account.config;

import com.tradecore.account.domain.AccountEntities.*; import jakarta.persistence.EntityManager; import org.springframework.boot.CommandLineRunner; import org.springframework.context.annotation.*; import org.springframework.transaction.support.TransactionTemplate; import java.math.BigDecimal; import java.util.UUID;

@Configuration @Profile("demo") public class DemoData {
  public static final UUID BUYER=UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),SELLER=UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),INSTRUMENT=UUID.fromString("11111111-1111-1111-1111-111111111111");
  @Bean CommandLineRunner seed(EntityManager em,TransactionTemplate tx){return args->tx.executeWithoutResult(s->{if(em.find(Account.class,BUYER)!=null)return;em.persist(new Account(BUYER,"DEMO-BUY-001","buyer",new BigDecimal("1000000")));em.persist(new Account(SELLER,"DEMO-SELL-001","seller",new BigDecimal("100000")));em.persist(new Position(BUYER,INSTRUMENT,0));em.persist(new Position(SELLER,INSTRUMENT,10000));});}
}

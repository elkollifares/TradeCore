package com.tradecore.account.event;

import com.tradecore.account.domain.AccountEntities.Outbox; import jakarta.persistence.*; import org.springframework.kafka.core.KafkaTemplate; import org.springframework.scheduling.annotation.Scheduled; import org.springframework.stereotype.Component; import org.springframework.transaction.annotation.Transactional; import java.util.concurrent.TimeUnit;

@Component public class OutboxPublisher {
  @PersistenceContext EntityManager em; private final KafkaTemplate<String,String> kafka; public OutboxPublisher(KafkaTemplate<String,String> kafka){this.kafka=kafka;}
  @Scheduled(fixedDelayString="${tradecore.outbox.delay-ms:500}") @Transactional public void publish(){for(Outbox event:em.createQuery("select o from Outbox o where o.publishedAt is null order by o.createdAt",Outbox.class).setMaxResults(100).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList())try{kafka.send("settlement.events.v1",event.eventId().toString(),event.payload()).get(5,TimeUnit.SECONDS);event.published();}catch(Exception e){throw new IllegalStateException("Outbox publication failed",e);}}
}

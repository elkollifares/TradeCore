package com.tradecore.event;

import com.tradecore.domain.*; import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty; import org.springframework.data.domain.PageRequest; import org.springframework.kafka.core.KafkaTemplate; import org.springframework.scheduling.annotation.Scheduled; import org.springframework.stereotype.Component; import org.springframework.transaction.annotation.Transactional; import java.util.concurrent.TimeUnit;

@Component @ConditionalOnProperty(name="tradecore.outbox.enabled",havingValue="true",matchIfMissing=true)
public class OutboxPublisher {
  private final OutboxEventRepository events; private final KafkaTemplate<String,String> kafka;
  public OutboxPublisher(OutboxEventRepository events,KafkaTemplate<String,String> kafka){this.events=events;this.kafka=kafka;}
  @Scheduled(fixedDelayString="${tradecore.outbox.delay-ms:1000}") @Transactional
  public void publish(){for(OutboxEvent event:events.findByPublishedAtIsNullOrderByCreatedAtAsc(PageRequest.of(0,100))){try{kafka.send(KafkaConfiguration.TOPIC,event.getEventId().toString(),event.getPayload()).get(5,TimeUnit.SECONDS);event.published();}catch(Exception e){throw new IllegalStateException("Outbox publication failed",e);}}}
}

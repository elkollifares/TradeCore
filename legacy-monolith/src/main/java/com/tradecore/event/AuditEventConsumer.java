package com.tradecore.event;

import com.tradecore.domain.*; import org.apache.kafka.clients.consumer.ConsumerRecord; import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty; import org.springframework.kafka.annotation.KafkaListener; import org.springframework.stereotype.Component; import org.springframework.transaction.annotation.Transactional; import java.util.UUID;

@Component @ConditionalOnProperty(name="tradecore.kafka.enabled",havingValue="true",matchIfMissing=true)
public class AuditEventConsumer {
  private final ProcessedEventRepository processed;
  public AuditEventConsumer(ProcessedEventRepository processed){this.processed=processed;}
  @KafkaListener(topics=KafkaConfiguration.TOPIC,groupId="tradecore-audit") @Transactional
  public void consume(ConsumerRecord<String,String> record){UUID id=UUID.fromString(record.key());if(processed.existsById(id))return;processed.save(new ProcessedEvent(id));}
}

package com.tradecore.event;

import org.apache.kafka.clients.admin.NewTopic; import org.apache.kafka.common.TopicPartition; import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty; import org.springframework.context.annotation.*; import org.springframework.kafka.config.TopicBuilder; import org.springframework.kafka.core.KafkaTemplate; import org.springframework.kafka.listener.*; import org.springframework.util.backoff.FixedBackOff;

@Configuration @ConditionalOnProperty(name="tradecore.kafka.enabled",havingValue="true",matchIfMissing=true)
public class KafkaConfiguration {
  public static final String TOPIC="tradecore.events", DLT="tradecore.events.DLT";
  @Bean NewTopic eventsTopic(){return TopicBuilder.name(TOPIC).partitions(6).replicas(1).build();}
  @Bean NewTopic deadLetterTopic(){return TopicBuilder.name(DLT).partitions(6).replicas(1).build();}
  @Bean DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String,String> template){DeadLetterPublishingRecoverer recoverer=new DeadLetterPublishingRecoverer(template,(record,error)->new TopicPartition(DLT,record.partition()));return new DefaultErrorHandler(recoverer,new FixedBackOff(1000,3));}
}

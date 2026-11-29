package com.tradecore.account.event;

import org.apache.kafka.clients.admin.NewTopic; import org.apache.kafka.common.TopicPartition; import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty; import org.springframework.context.annotation.*; import org.springframework.kafka.config.TopicBuilder; import org.springframework.kafka.core.KafkaTemplate; import org.springframework.kafka.listener.*; import org.springframework.util.backoff.FixedBackOff;

@Configuration @ConditionalOnProperty(name="tradecore.kafka.enabled",havingValue="true",matchIfMissing=true) public class MessagingConfiguration {
  @Bean NewTopic tradeExecuted(){return TopicBuilder.name("trade.executed.v1").partitions(6).replicas(1).build();}
  @Bean NewTopic settlementEvents(){return TopicBuilder.name("settlement.events.v1").partitions(3).replicas(1).build();}
  @Bean NewTopic reservationCommands(){return TopicBuilder.name("reservation.commands.v1").partitions(6).replicas(1).build();}
  @Bean NewTopic deadLetters(){return TopicBuilder.name("trade.executed.v1.DLT").partitions(6).replicas(1).build();}
  @Bean NewTopic reservationDeadLetters(){return TopicBuilder.name("reservation.commands.v1.DLT").partitions(6).replicas(1).build();}
  @Bean DefaultErrorHandler errors(KafkaTemplate<String,String> kafka){return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafka,(r,e)->new TopicPartition(r.topic()+".DLT",r.partition())),new FixedBackOff(500,4));}
}

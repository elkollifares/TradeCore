package com.tradecore.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="outbox_events",indexes=@Index(name="idx_outbox_unpublished",columnList="published_at,created_at"))
public class OutboxEvent extends BaseEntity {
  @Column(nullable=false,unique=true) private UUID eventId;
  @Column(nullable=false) private String eventType; @Column(nullable=false) private String aggregateType; @Column(nullable=false) private UUID aggregateId;
  @Column(nullable=false,columnDefinition="text") private String payload; private Instant publishedAt;
  protected OutboxEvent() {} public OutboxEvent(String type,String aggregateType,UUID aggregateId,String payload){this.eventId=UUID.randomUUID();this.eventType=type;this.aggregateType=aggregateType;this.aggregateId=aggregateId;this.payload=payload;}
  public void published(){publishedAt=Instant.now();} public UUID getEventId(){return eventId;} public String getEventType(){return eventType;} public String getPayload(){return payload;} public Instant getPublishedAt(){return publishedAt;}
}

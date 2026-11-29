package com.tradecore.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="processed_events")
public class ProcessedEvent {
  @Id private UUID eventId; @Column(nullable=false) private Instant processedAt;
  protected ProcessedEvent() {} public ProcessedEvent(UUID eventId){this.eventId=eventId;this.processedAt=Instant.now();}
}

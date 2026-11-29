package com.tradecore.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@MappedSuperclass
public abstract class BaseEntity {
  @Id protected UUID id;
  @Column(nullable=false, updatable=false) protected Instant createdAt;
  protected Instant updatedAt;
  @PrePersist void insert() { if (id == null) id = UUID.randomUUID(); createdAt = updatedAt = Instant.now(); }
  @PreUpdate void update() { updatedAt = Instant.now(); }
  public UUID getId() { return id; }
  public Instant getCreatedAt() { return createdAt; }
}

package com.tradecore.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="audit_records",indexes=@Index(name="idx_audit_entity",columnList="entity_type,entity_id"))
public class AuditRecord extends BaseEntity {
  @Enumerated(EnumType.STRING) @Column(nullable=false) private Types.AuditType type;
  @Column(name="entity_type",nullable=false) private String entityType; @Column(name="entity_id",nullable=false) private UUID entityId;
  @Column(length=1000) private String detail;
  protected AuditRecord() {} public AuditRecord(Types.AuditType type,String entityType,UUID entityId,String detail){this.type=type;this.entityType=entityType;this.entityId=entityId;this.detail=detail;}
}

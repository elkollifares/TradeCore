package com.tradecore.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="settlements")
public class Settlement extends BaseEntity {
  @Column(name="trade_id",nullable=false,unique=true) private UUID tradeId;
  @Enumerated(EnumType.STRING) @Column(nullable=false) private Types.SettlementStatus status=Types.SettlementStatus.PENDING;
  private String failureReason;
  protected Settlement() {} public Settlement(UUID tradeId){this.tradeId=tradeId;}
  public void settled(){if(status!=Types.SettlementStatus.PENDING)throw new IllegalStateException("Settlement already processed");status=Types.SettlementStatus.SETTLED;}
  public void failed(String reason){if(status!=Types.SettlementStatus.PENDING)throw new IllegalStateException("Settlement already processed");status=Types.SettlementStatus.FAILED;failureReason=reason;}
  public UUID getTradeId(){return tradeId;} public Types.SettlementStatus getStatus(){return status;} public String getFailureReason(){return failureReason;}
}

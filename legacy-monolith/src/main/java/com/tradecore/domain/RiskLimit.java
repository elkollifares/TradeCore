package com.tradecore.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity @Table(name="risk_limits")
public class RiskLimit extends BaseEntity {
  @Column(name="account_id",nullable=false,unique=true) private UUID accountId;
  @Column(nullable=false) private long maxOrderQuantity;
  @Column(nullable=false,precision=19,scale=4) private BigDecimal maxOrderValue;
  @Column(nullable=false,precision=19,scale=4) private BigDecimal maxAccountExposure;
  @Column(nullable=false,precision=19,scale=4) private BigDecimal maxInstrumentExposure;
  protected RiskLimit() {}
  public RiskLimit(UUID accountId,long maxQuantity,BigDecimal maxValue,BigDecimal maxExposure){this(accountId,maxQuantity,maxValue,maxExposure,maxExposure);}
  public RiskLimit(UUID accountId,long maxQuantity,BigDecimal maxValue,BigDecimal maxExposure,BigDecimal maxInstrumentExposure){this.accountId=accountId;configure(maxQuantity,maxValue,maxExposure,maxInstrumentExposure);}
  public void configure(long maxQuantity,BigDecimal maxValue,BigDecimal maxExposure,BigDecimal instrumentExposure){if(maxQuantity<=0)throw new IllegalArgumentException("Maximum quantity must be positive");this.maxOrderQuantity=maxQuantity;this.maxOrderValue=Money.amount(maxValue);this.maxAccountExposure=Money.amount(maxExposure);this.maxInstrumentExposure=Money.amount(instrumentExposure);}
  public UUID getAccountId(){return accountId;} public long getMaxOrderQuantity(){return maxOrderQuantity;} public BigDecimal getMaxOrderValue(){return maxOrderValue;} public BigDecimal getMaxAccountExposure(){return maxAccountExposure;} public BigDecimal getMaxInstrumentExposure(){return maxInstrumentExposure;}
}

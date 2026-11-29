package com.tradecore.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity @Table(name="accounts", indexes=@Index(name="idx_accounts_owner", columnList="owner_id"))
public class Account extends BaseEntity {
  @Column(nullable=false, unique=true) private String accountNumber;
  @Column(name="owner_id", nullable=false) private UUID ownerId;
  @Column(nullable=false, precision=19, scale=4) private BigDecimal availableCash;
  @Column(nullable=false, precision=19, scale=4) private BigDecimal reservedCash = BigDecimal.ZERO.setScale(4);
  @Version private long version;
  protected Account() {}
  public Account(String accountNumber, UUID ownerId, BigDecimal cash) { this.accountNumber=accountNumber; this.ownerId=ownerId; this.availableCash=Money.amount(cash); }
  public void reserve(BigDecimal value) { value=Money.amount(value); if (availableCash.compareTo(value)<0) throw new IllegalStateException("Insufficient available cash"); availableCash=availableCash.subtract(value); reservedCash=reservedCash.add(value); }
  public void release(BigDecimal value) { value=Money.amount(value); if (reservedCash.compareTo(value)<0) throw new IllegalStateException("Reserved cash invariant violated"); reservedCash=reservedCash.subtract(value); availableCash=availableCash.add(value); }
  public void debitReserved(BigDecimal value) { value=Money.amount(value); if (reservedCash.compareTo(value)<0) throw new IllegalStateException("Reserved cash invariant violated"); reservedCash=reservedCash.subtract(value); }
  public void credit(BigDecimal value) { availableCash=Money.amount(availableCash.add(value)); }
  public String getAccountNumber(){return accountNumber;} public UUID getOwnerId(){return ownerId;} public BigDecimal getAvailableCash(){return availableCash;} public BigDecimal getReservedCash(){return reservedCash;}
}

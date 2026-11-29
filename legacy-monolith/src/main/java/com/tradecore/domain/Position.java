package com.tradecore.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name="positions", uniqueConstraints=@UniqueConstraint(name="uk_position_account_instrument", columnNames={"account_id","instrument_id"}))
public class Position extends BaseEntity {
  @Column(name="account_id",nullable=false) private UUID accountId;
  @Column(name="instrument_id",nullable=false) private UUID instrumentId;
  @Column(nullable=false) private long quantity;
  @Column(nullable=false) private long reservedQuantity;
  @Version private long version;
  protected Position() {} public Position(UUID accountId,UUID instrumentId,long quantity){this.accountId=accountId;this.instrumentId=instrumentId;this.quantity=quantity;}
  public void reserve(long amount){if(amount<=0||quantity-reservedQuantity<amount)throw new IllegalStateException("Insufficient available position");reservedQuantity+=amount;}
  public void release(long amount){if(amount<0||reservedQuantity<amount)throw new IllegalStateException("Reserved position invariant violated");reservedQuantity-=amount;}
  public void settleSale(long amount){release(amount);quantity-=amount;if(quantity<0)throw new IllegalStateException("Negative position");}
  public void settlePurchase(long amount){quantity=Math.addExact(quantity,amount);}
  public UUID getAccountId(){return accountId;} public UUID getInstrumentId(){return instrumentId;} public long getQuantity(){return quantity;} public long getReservedQuantity(){return reservedQuantity;}
}

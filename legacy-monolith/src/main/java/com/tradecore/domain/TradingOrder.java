package com.tradecore.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity @Table(name="orders", uniqueConstraints=@UniqueConstraint(name="uk_order_account_idempotency",columnNames={"account_id","idempotency_key"}), indexes={@Index(name="idx_orders_account_status",columnList="account_id,status"),@Index(name="idx_orders_instrument_status",columnList="instrument_id,status")})
public class TradingOrder extends BaseEntity {
  @Column(name="account_id",nullable=false) private UUID accountId;
  @Column(name="instrument_id",nullable=false) private UUID instrumentId;
  @Enumerated(EnumType.STRING) @Column(nullable=false) private Types.Side side;
  @Enumerated(EnumType.STRING) @Column(nullable=false) private Types.OrderType type;
  @Enumerated(EnumType.STRING) @Column(nullable=false) private Types.OrderStatus status=Types.OrderStatus.NEW;
  @Column(nullable=false) private long quantity;
  @Column(nullable=false) private long filledQuantity;
  @Column(precision=19,scale=4) private BigDecimal limitPrice;
  @Column(nullable=false,precision=19,scale=4) private BigDecimal reservedValue=BigDecimal.ZERO.setScale(4);
  @Column(name="idempotency_key",nullable=false,length=100) private String idempotencyKey;
  private String rejectionReason;
  @Version private long version;
  protected TradingOrder() {}
  public TradingOrder(UUID accountId,UUID instrumentId,Types.Side side,Types.OrderType type,long quantity,BigDecimal limitPrice,String key){this.accountId=accountId;this.instrumentId=instrumentId;this.side=side;this.type=type;this.quantity=quantity;this.limitPrice=limitPrice==null?null:Money.amount(limitPrice);this.idempotencyKey=key;}
  public void reserveValue(BigDecimal value){this.reservedValue=Money.amount(value);}
  public BigDecimal consumeReservedValue(BigDecimal value){value=Money.amount(value);if(reservedValue.compareTo(value)<0)throw new IllegalStateException("Order reservation invariant violated");reservedValue=reservedValue.subtract(value);return value;}
  public BigDecimal releaseReservedValue(){BigDecimal result=reservedValue;reservedValue=BigDecimal.ZERO.setScale(4);return result;}
  public void accept(){transition(Types.OrderStatus.ACCEPTED);}
  public void reject(String reason){transition(Types.OrderStatus.REJECTED);rejectionReason=reason;}
  public void cancel(){if(status!=Types.OrderStatus.ACCEPTED&&status!=Types.OrderStatus.PARTIALLY_FILLED)throw new IllegalStateException("Order is not cancellable");status=Types.OrderStatus.CANCELLED;}
  public void fill(long amount){if(amount<=0||amount>remaining())throw new IllegalArgumentException("Invalid fill quantity");filledQuantity+=amount;status=filledQuantity==quantity?Types.OrderStatus.FILLED:Types.OrderStatus.PARTIALLY_FILLED;}
  private void transition(Types.OrderStatus target){if(status!=Types.OrderStatus.NEW)throw new IllegalStateException("Invalid order transition");status=target;}
  public long remaining(){return quantity-filledQuantity;}
  public UUID getAccountId(){return accountId;} public UUID getInstrumentId(){return instrumentId;} public Types.Side getSide(){return side;} public Types.OrderType getType(){return type;} public Types.OrderStatus getStatus(){return status;} public long getQuantity(){return quantity;} public long getFilledQuantity(){return filledQuantity;} public BigDecimal getLimitPrice(){return limitPrice;} public BigDecimal getReservedValue(){return reservedValue;} public String getIdempotencyKey(){return idempotencyKey;} public String getRejectionReason(){return rejectionReason;}
}

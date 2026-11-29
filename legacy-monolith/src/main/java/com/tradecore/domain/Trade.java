package com.tradecore.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity @Table(name="trades",uniqueConstraints=@UniqueConstraint(name="uk_trade_match",columnNames={"buy_order_id","sell_order_id","sequence_number"}), indexes=@Index(name="idx_trades_instrument_created",columnList="instrument_id,created_at"))
public class Trade extends BaseEntity {
  @Column(name="buy_order_id",nullable=false) private UUID buyOrderId; @Column(name="sell_order_id",nullable=false) private UUID sellOrderId;
  @Column(name="buyer_account_id",nullable=false) private UUID buyerAccountId; @Column(name="seller_account_id",nullable=false) private UUID sellerAccountId;
  @Column(name="instrument_id",nullable=false) private UUID instrumentId; @Column(nullable=false) private long quantity;
  @Column(nullable=false,precision=19,scale=4) private BigDecimal price; @Column(name="sequence_number",nullable=false) private long sequenceNumber;
  protected Trade() {}
  public Trade(UUID buyOrderId,UUID sellOrderId,UUID buyer,UUID seller,UUID instrument,long quantity,BigDecimal price,long sequence){this.buyOrderId=buyOrderId;this.sellOrderId=sellOrderId;this.buyerAccountId=buyer;this.sellerAccountId=seller;this.instrumentId=instrument;this.quantity=quantity;this.price=Money.amount(price);this.sequenceNumber=sequence;}
  public UUID getBuyOrderId(){return buyOrderId;} public UUID getSellOrderId(){return sellOrderId;} public UUID getBuyerAccountId(){return buyerAccountId;} public UUID getSellerAccountId(){return sellerAccountId;} public UUID getInstrumentId(){return instrumentId;} public long getQuantity(){return quantity;} public BigDecimal getPrice(){return price;}
}

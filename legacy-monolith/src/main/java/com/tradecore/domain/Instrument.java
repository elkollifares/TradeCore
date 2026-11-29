package com.tradecore.domain;

import jakarta.persistence.*;

@Entity @Table(name="instruments")
public class Instrument extends BaseEntity {
  @Column(nullable=false, unique=true, length=20) private String symbol;
  @Column(nullable=false) private String name;
  @Column(nullable=false) private boolean active=true;
  protected Instrument() {} public Instrument(String symbol,String name){this.symbol=symbol;this.name=name;}
  public String getSymbol(){return symbol;} public String getName(){return name;} public boolean isActive(){return active;}
}

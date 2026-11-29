package com.tradecore.common.api;

public final class TradingTypes {
  private TradingTypes() {}
  public enum Side { BUY, SELL }
  public enum OrderType { MARKET, LIMIT }
  public enum OrderStatus { NEW, RISK_PENDING, RESERVATION_PENDING, ACCEPTED, PARTIALLY_FILLED, FILLED, CANCELLED, REJECTED }
  public enum SettlementStatus { PENDING, SETTLED, FAILED }
  public enum ReservationStatus { ACTIVE, PARTIALLY_CONSUMED, CONSUMED, RELEASED }
  public enum Role { USER, TRADER, RISK_MANAGER, ADMIN }
}

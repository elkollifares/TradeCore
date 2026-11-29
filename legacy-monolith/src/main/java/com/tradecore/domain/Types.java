package com.tradecore.domain;

public final class Types {
  private Types() {}
  public enum Side { BUY, SELL }
  public enum OrderType { MARKET, LIMIT }
  public enum OrderStatus { NEW, ACCEPTED, PARTIALLY_FILLED, FILLED, CANCELLED, REJECTED }
  public enum SettlementStatus { PENDING, SETTLED, FAILED }
  public enum Role { USER, TRADER, RISK_MANAGER, ADMIN }
  public enum AuditType { ACCOUNT_CREATED, ORDER_ACCEPTED, ORDER_REJECTED, ORDER_CANCELLED, TRADE_EXECUTED, SETTLEMENT_COMPLETED, SETTLEMENT_FAILED }
}

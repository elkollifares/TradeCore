package com.tradecore.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class PlatformEvents {
  private PlatformEvents() {}
  public record TradeExecuted(UUID eventId,String correlationId,UUID tradeId,UUID buyOrderId,UUID sellOrderId,UUID buyerAccountId,UUID sellerAccountId,UUID instrumentId,long quantity,BigDecimal price,boolean buyOrderComplete,boolean sellOrderComplete,Instant occurredAt) {}
  public record SettlementCompleted(UUID eventId,String correlationId,UUID settlementId,UUID tradeId,Instant occurredAt) {}
  public record SettlementFailed(UUID eventId,String correlationId,UUID settlementId,UUID tradeId,String reason,Instant occurredAt) {}
  public record OrderRiskRejected(UUID eventId,String correlationId,UUID orderId,UUID accountId,String reason,Instant occurredAt) {}
  public record ReservationReleaseRequested(UUID eventId,String correlationId,UUID operationId,UUID orderId,String reason,Instant occurredAt) {}
}

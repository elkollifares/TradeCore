package com.tradecore.common.api;

import com.tradecore.common.api.TradingTypes.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class Contracts {
  private Contracts() {}
  public record SubmitOrderRequest(@NotNull UUID accountId,@NotNull UUID instrumentId,@NotNull Side side,@NotNull OrderType type,@Positive long quantity,@NotNull @Positive BigDecimal price,@NotBlank @Size(max=100) String idempotencyKey) {}
  public record OrderView(UUID id,UUID accountId,UUID instrumentId,Side side,OrderType type,OrderStatus status,long quantity,long filledQuantity,BigDecimal limitPrice,String rejectionReason,Instant createdAt) {}
  public record AccountSnapshot(UUID accountId,String ownerUsername,BigDecimal availableCash,BigDecimal reservedCash,long availablePosition,long totalPosition,long version) {}
  public record RiskCheckRequest(UUID orderId,UUID accountId,UUID instrumentId,Side side,long quantity,BigDecimal valuationPrice,BigDecimal availableCash,BigDecimal reservedCash,long availablePosition,long totalPosition,String correlationId) {}
  public record RiskDecision(UUID decisionId,boolean approved,String reason,BigDecimal projectedAccountExposure,BigDecimal projectedInstrumentExposure,Instant decidedAt) {}
  public record ConfigureRiskLimit(@Positive long maxOrderQuantity,@NotNull @Positive BigDecimal maxOrderValue,@NotNull @Positive BigDecimal maxAccountExposure,@NotNull @Positive BigDecimal maxInstrumentExposure) {}
  public record ReservationRequest(UUID operationId,UUID orderId,UUID accountId,UUID instrumentId,Side side,long quantity,BigDecimal reservationPrice,String correlationId) {}
  public record ReservationResult(UUID reservationId,String status,BigDecimal reservedCash,long reservedQuantity) {}
  public record ReservationView(UUID orderId,UUID instrumentId,Side side,long remainingQuantity,BigDecimal remainingCash,ReservationStatus status) {}
  public record ReleaseReservationRequest(UUID operationId,UUID orderId,String reason) {}
  public record TradeView(UUID id,UUID buyOrderId,UUID sellOrderId,UUID instrumentId,long quantity,BigDecimal price,Instant executedAt) {}
  public record AccountReferenceView(UUID id,String accountNumber) {}
  public record AccountView(UUID id,String accountNumber,BigDecimal availableCash,BigDecimal reservedCash) {}
  public record PositionView(UUID instrumentId,long quantity,long reservedQuantity) {}
  public record SettlementView(UUID id,UUID tradeId,SettlementStatus status,String failureReason,Instant createdAt) {}
  public record TransactionView(UUID id,UUID accountId,UUID tradeId,String type,BigDecimal amount,long quantity,Instant createdAt) {}
  public record ReconciliationView(boolean consistent,BigDecimal accountReservedCash,BigDecimal reservationCash,long positionReserved,long reservationQuantity) {}
  public record LoginRequest(@NotBlank String username,@NotBlank String password) {}
  public record TokenResponse(String token,String tokenType,long expiresInSeconds) {}
  public record ApiError(String code,String message,String correlationId,Instant timestamp) {}
}

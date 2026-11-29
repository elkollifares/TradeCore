package com.tradecore.api;

import com.tradecore.domain.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public final class ApiModels {
  private ApiModels() {}
  public record LoginRequest(@NotBlank String username,@NotBlank String password) {}
  public record TokenResponse(String token,String tokenType,long expiresInSeconds) {}
  public record CreateAccountRequest(@NotBlank String accountNumber,@NotNull @PositiveOrZero BigDecimal initialCash) {}
  public record AccountResponse(UUID id,String accountNumber,UUID ownerId,BigDecimal availableCash,BigDecimal reservedCash) { public static AccountResponse from(Account a){return new AccountResponse(a.getId(),a.getAccountNumber(),a.getOwnerId(),a.getAvailableCash(),a.getReservedCash());} }
  public record CreateInstrumentRequest(@NotBlank @Size(max=20) String symbol,@NotBlank String name) {}
  public record InstrumentResponse(UUID id,String symbol,String name,boolean active){public static InstrumentResponse from(Instrument i){return new InstrumentResponse(i.getId(),i.getSymbol(),i.getName(),i.isActive());}}
  public record ConfigureRiskRequest(@Positive long maxOrderQuantity,@NotNull @Positive BigDecimal maxOrderValue,@NotNull @Positive BigDecimal maxAccountExposure,@NotNull @Positive BigDecimal maxInstrumentExposure) {}
  public record PositionResponse(UUID instrumentId,long quantity,long reservedQuantity){public static PositionResponse from(Position p){return new PositionResponse(p.getInstrumentId(),p.getQuantity(),p.getReservedQuantity());}}
  public record OrderRequest(@NotNull UUID accountId,@NotNull UUID instrumentId,@NotNull Types.Side side,@NotNull Types.OrderType type,@Positive long quantity,@Positive BigDecimal price,@NotBlank @Size(max=100) String idempotencyKey) {}
  public record OrderResponse(UUID id,UUID accountId,UUID instrumentId,Types.Side side,Types.OrderType type,Types.OrderStatus status,long quantity,long filledQuantity,BigDecimal limitPrice,String rejectionReason,Instant createdAt) { public static OrderResponse from(TradingOrder o){return new OrderResponse(o.getId(),o.getAccountId(),o.getInstrumentId(),o.getSide(),o.getType(),o.getStatus(),o.getQuantity(),o.getFilledQuantity(),o.getLimitPrice(),o.getRejectionReason(),o.getCreatedAt());} }
  public record TradeResponse(UUID id,UUID buyOrderId,UUID sellOrderId,long quantity,BigDecimal price,Instant createdAt){public static TradeResponse from(Trade t){return new TradeResponse(t.getId(),t.getBuyOrderId(),t.getSellOrderId(),t.getQuantity(),t.getPrice(),t.getCreatedAt());}}
  public record SettlementResponse(UUID id,UUID tradeId,Types.SettlementStatus status,String failureReason,Instant createdAt){public static SettlementResponse from(Settlement s){return new SettlementResponse(s.getId(),s.getTradeId(),s.getStatus(),s.getFailureReason(),s.getCreatedAt());}}
  public record ErrorResponse(String code,String message,String correlationId,Instant timestamp) {}
}

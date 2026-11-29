package com.tradecore.ai.service;

import com.tradecore.common.api.Contracts.OrderView;
import com.tradecore.common.api.Contracts.ReconciliationView;
import com.tradecore.common.api.Contracts.ReservationView;
import com.tradecore.common.api.Contracts.SettlementView;
import com.tradecore.common.api.Contracts.TradeView;
import com.tradecore.common.api.TradingTypes.OrderStatus;
import com.tradecore.common.api.TradingTypes.Side;
import com.tradecore.common.api.TradingTypes.SettlementStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FinancialReconciliationService {
  public ConsistencyReport reconcile(UUID accountId, ReconciliationView aggregate,
                                     List<ReservationView> reservations, List<OrderView> orders,
                                     List<TradeView> trades, List<SettlementView> settlements) {
    Map<UUID, OrderView> ordersById = new HashMap<>();
    orders.forEach(order -> ordersById.put(order.id(), order));
    Set<UUID> settledTrades = new HashSet<>();
    settlements.stream().filter(item -> item.status() == SettlementStatus.SETTLED)
        .map(SettlementView::tradeId).forEach(settledTrades::add);

    Map<UUID, List<TradeView>> tradesByOrder = new HashMap<>();
    for (TradeView trade : trades) {
      tradesByOrder.computeIfAbsent(trade.buyOrderId(), ignored -> new ArrayList<>()).add(trade);
      tradesByOrder.computeIfAbsent(trade.sellOrderId(), ignored -> new ArrayList<>()).add(trade);
    }

    BigDecimal orphanedCash = BigDecimal.ZERO;
    long unreleasedShares = 0;
    List<UUID> orphanedOrders = new ArrayList<>();
    Set<UUID> reservedOrders = new HashSet<>();
    for (ReservationView reservation : reservations) {
      reservedOrders.add(reservation.orderId());
      OrderView order = ordersById.get(reservation.orderId());
      boolean orphaned = order == null || order.status() == OrderStatus.CANCELLED
          || order.status() == OrderStatus.REJECTED
          || order.status() == OrderStatus.FILLED
          && allTradesSettled(tradesByOrder.getOrDefault(order.id(), List.of()), settledTrades);
      if (orphaned) {
        orphanedOrders.add(reservation.orderId());
        if (reservation.side() == Side.BUY) orphanedCash = orphanedCash.add(reservation.remainingCash());
        if (reservation.side() == Side.SELL) unreleasedShares += reservation.remainingQuantity();
      }
    }

    List<UUID> missingReservations = orders.stream()
        .filter(order -> order.status() == OrderStatus.ACCEPTED
            || order.status() == OrderStatus.PARTIALLY_FILLED)
        .map(OrderView::id).filter(orderId -> !reservedOrders.contains(orderId)).toList();
    List<UUID> unsettledTrades = trades.stream().map(TradeView::id)
        .filter(tradeId -> !settledTrades.contains(tradeId)).distinct().toList();

    BigDecimal cashReservationDifference = aggregate.accountReservedCash()
        .subtract(aggregate.reservationCash()).abs();
    long shareReservationDifference = Math.abs(
        aggregate.positionReserved() - aggregate.reservationQuantity());
    boolean consistent = aggregate.consistent() && orphanedCash.signum() == 0
        && unreleasedShares == 0 && missingReservations.isEmpty();
    List<String> warnings = new ArrayList<>();
    if (orphanedCash.signum() > 0) warnings.add("Cash remains reserved for a terminal or fully settled order");
    if (unreleasedShares > 0) warnings.add("Shares remain reserved for a terminal or fully settled order");
    if (!missingReservations.isEmpty()) warnings.add("An open order has no corresponding live reservation");
    if (cashReservationDifference.signum() > 0) warnings.add("Account and reservation cash totals differ");
    if (shareReservationDifference > 0) warnings.add("Position and reservation share totals differ");
    if (!unsettledTrades.isEmpty()) warnings.add("Executed trades are still awaiting settlement");

    return new ConsistencyReport(accountId, consistent, aggregate.accountReservedCash(),
        aggregate.reservationCash(), aggregate.positionReserved(), aggregate.reservationQuantity(),
        orphanedCash, unreleasedShares, cashReservationDifference, shareReservationDifference,
        List.copyOf(orphanedOrders), missingReservations, unsettledTrades, List.copyOf(warnings));
  }

  private static boolean allTradesSettled(List<TradeView> trades, Set<UUID> settledTrades) {
    return trades.isEmpty() || trades.stream().allMatch(trade -> settledTrades.contains(trade.id()));
  }

  public record ConsistencyReport(
      UUID accountId,
      boolean consistent,
      BigDecimal accountReservedCash,
      BigDecimal liveReservationCash,
      long positionReservedShares,
      long liveReservationShares,
      BigDecimal orphanedCash,
      long unreleasedShares,
      BigDecimal cashReservationDifference,
      long shareReservationDifference,
      List<UUID> orphanedOrderIds,
      List<UUID> openOrdersWithoutReservation,
      List<UUID> unsettledTradeIds,
      List<String> warnings) {}
}

package com.tradecore.trading;

import com.tradecore.domain.*;
import com.tradecore.event.DomainEventService;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class TradeExecutionService {
  public enum Result { EXECUTED, STALE }
  private final TradingOrderRepository orders; private final TradeRepository trades; private final AccountRepository accounts; private final PositionRepository positions; private final SettlementRepository settlements; private final AuditRecordRepository audits; private final DomainEventService events; private final MeterRegistry metrics; private final AtomicLong sequence=new AtomicLong();
  public TradeExecutionService(TradingOrderRepository o,TradeRepository t,AccountRepository a,PositionRepository p,SettlementRepository s,AuditRecordRepository ar,DomainEventService e,MeterRegistry metrics){orders=o;trades=t;accounts=a;positions=p;settlements=s;audits=ar;events=e;this.metrics=metrics;}
  @Transactional
  public Result execute(OrderBook.Match match){
    List<UUID> orderIds=new ArrayList<>(List.of(match.buy().orderId(),match.sell().orderId()));orderIds.sort(Comparator.comparing(UUID::toString));
    TradingOrder first=orders.lockById(orderIds.get(0)).orElse(null),second=orders.lockById(orderIds.get(1)).orElse(null);if(first==null||second==null)return Result.STALE;
    TradingOrder buy=first.getSide()==Types.Side.BUY?first:second,sell=first.getSide()==Types.Side.SELL?first:second;
    if(!executable(buy,match.quantity())||!executable(sell,match.quantity()))return Result.STALE;
    BigDecimal value=Money.multiply(match.price(),match.quantity()); if(buy.getReservedValue().compareTo(value)<0)return Result.STALE;
    List<UUID> accountIds=new ArrayList<>(List.of(buy.getAccountId(),sell.getAccountId()));accountIds.sort(Comparator.comparing(UUID::toString));
    Account a1=accounts.lockById(accountIds.get(0)).orElseThrow(),a2=accounts.lockById(accountIds.get(1)).orElseThrow();
    Account buyer=a1.getId().equals(buy.getAccountId())?a1:a2,seller=a1.getId().equals(sell.getAccountId())?a1:a2;
    Position sellerPosition=positions.lock(sell.getAccountId(),sell.getInstrumentId()).orElseThrow();
    Position buyerPosition=positions.lock(buy.getAccountId(),buy.getInstrumentId()).orElseGet(()->positions.save(new Position(buy.getAccountId(),buy.getInstrumentId(),0)));
    buy.fill(match.quantity());sell.fill(match.quantity());buy.consumeReservedValue(value);buyer.debitReserved(value);sellerPosition.settleSale(match.quantity());buyerPosition.settlePurchase(match.quantity());seller.credit(value);
    if(buy.getStatus()==Types.OrderStatus.FILLED){BigDecimal improvement=buy.releaseReservedValue();if(improvement.signum()>0)buyer.release(improvement);}
    Trade trade=trades.save(new Trade(buy.getId(),sell.getId(),buyer.getId(),seller.getId(),buy.getInstrumentId(),match.quantity(),match.price(),sequence.incrementAndGet()));
    Settlement settlement=new Settlement(trade.getId());settlements.save(settlement);settlement.settled();
    audits.save(new AuditRecord(Types.AuditType.TRADE_EXECUTED,"Trade",trade.getId(),"quantity="+match.quantity()));audits.save(new AuditRecord(Types.AuditType.SETTLEMENT_COMPLETED,"Settlement",settlement.getId(),null));
    events.record("TradeExecuted","Trade",trade.getId(),Map.of("tradeId",trade.getId(),"quantity",match.quantity(),"price",match.price()));events.record("SettlementCompleted","Settlement",settlement.getId(),Map.of("tradeId",trade.getId()));metrics.counter("tradecore.trades.executed").increment();metrics.counter("tradecore.settlements.completed").increment();
    return Result.EXECUTED;
  }
  private static boolean executable(TradingOrder order,long quantity){return (order.getStatus()==Types.OrderStatus.ACCEPTED||order.getStatus()==Types.OrderStatus.PARTIALLY_FILLED)&&order.remaining()>=quantity;}
}

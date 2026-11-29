package com.tradecore.order;

import com.tradecore.api.*;
import com.tradecore.domain.*;
import com.tradecore.event.DomainEventService;
import com.tradecore.risk.RiskService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.util.*;

@Service
public class OrderService {
  private final TradingOrderRepository orders; private final AccountRepository accounts; private final InstrumentRepository instruments; private final PositionRepository positions; private final RiskService risk; private final AuditRecordRepository audits; private final DomainEventService events; private final MeterRegistry metrics;
  public OrderService(TradingOrderRepository o,AccountRepository a,InstrumentRepository i,PositionRepository p,RiskService r,AuditRecordRepository ar,DomainEventService e,MeterRegistry metrics){orders=o;accounts=a;instruments=i;positions=p;risk=r;audits=ar;events=e;this.metrics=metrics;}
  @Transactional(isolation=Isolation.READ_COMMITTED)
  public TradingOrder submit(ApiModels.OrderRequest request){
    Optional<TradingOrder> duplicate=orders.findByAccountIdAndIdempotencyKey(request.accountId(),request.idempotencyKey()); if(duplicate.isPresent())return duplicate.get();
    if(request.type()==Types.OrderType.LIMIT&&request.price()==null)throw new IllegalArgumentException("LIMIT order requires price");
    if(request.price()==null)throw new IllegalArgumentException("MARKET order requires an indicative price for pre-trade risk reservation");
    Instrument instrument=instruments.findById(request.instrumentId()).filter(Instrument::isActive).orElseThrow(()->new Exceptions.NotFound("Instrument not found or inactive"));
    Account account=accounts.lockById(request.accountId()).orElseThrow(()->new Exceptions.NotFound("Account not found"));
    Position position=positions.lock(account.getId(),instrument.getId()).orElse(null);
    TradingOrder order=new TradingOrder(account.getId(),instrument.getId(),request.side(),request.type(),request.quantity(),request.type()==Types.OrderType.LIMIT?request.price():null,request.idempotencyKey());
    try { risk.validate(account,position,order,request.price()); }
    catch(Exceptions.RiskRejected rejected){order.reject(rejected.getMessage());orders.save(order);audits.save(new AuditRecord(Types.AuditType.ORDER_REJECTED,"Order",order.getId(),rejected.getMessage()));events.record("OrderRejected","Order",order.getId(),Map.of("reason",rejected.getMessage()));metrics.counter("tradecore.risk.rejections","reason",rejected.getMessage()).increment();return order;}
    if(order.getSide()==Types.Side.BUY){BigDecimal reservation=Money.multiply(request.price(),request.quantity());account.reserve(reservation);order.reserveValue(reservation);} else {position.reserve(request.quantity());}
    order.accept();
    try { orders.saveAndFlush(order); } catch(DataIntegrityViolationException race){return orders.findByAccountIdAndIdempotencyKey(request.accountId(),request.idempotencyKey()).orElseThrow(()->race);}
    audits.save(new AuditRecord(Types.AuditType.ORDER_ACCEPTED,"Order",order.getId(),null)); events.accepted(order); metrics.counter("tradecore.orders.accepted","side",order.getSide().name()).increment(); return order;
  }
  @Transactional
  public TradingOrder cancel(UUID id){TradingOrder order=orders.lockById(id).orElseThrow(()->new Exceptions.NotFound("Order not found"));long remaining=order.remaining();order.cancel();if(order.getSide()==Types.Side.BUY){accounts.lockById(order.getAccountId()).orElseThrow().release(order.releaseReservedValue());}else{positions.lock(order.getAccountId(),order.getInstrumentId()).orElseThrow().release(remaining);}audits.save(new AuditRecord(Types.AuditType.ORDER_CANCELLED,"Order",id,null));events.record("OrderCancelled","Order",id,Map.of("orderId",id));return order;}
  @Transactional(readOnly=true) public TradingOrder get(UUID id){return orders.findById(id).orElseThrow(()->new Exceptions.NotFound("Order not found"));}
  @Transactional(readOnly=true) public Page<TradingOrder> byAccount(UUID account,Pageable page){return orders.findByAccountId(account,page);}
  @Transactional(readOnly=true) public Page<TradingOrder> byStatus(Types.OrderStatus status,Pageable page){return orders.findByStatus(status,page);}
}

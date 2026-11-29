package com.tradecore.trading;

import com.tradecore.domain.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

public final class OrderBook {
  public record Entry(UUID orderId,UUID accountId,Types.Side side,Types.OrderType type,BigDecimal price,long sequence,long remaining) {
    Entry withRemaining(long value){return new Entry(orderId,accountId,side,type,price,sequence,value);}
  }
  public record Match(Entry buy,Entry sell,long quantity,BigDecimal price) {}
  private static final Comparator<Entry> BUYS=Comparator.<Entry,Integer>comparing(e->e.type()==Types.OrderType.MARKET?0:1).thenComparing(Entry::price,Comparator.nullsFirst(Comparator.reverseOrder())).thenComparingLong(Entry::sequence);
  private static final Comparator<Entry> SELLS=Comparator.<Entry,Integer>comparing(e->e.type()==Types.OrderType.MARKET?0:1).thenComparing(Entry::price,Comparator.nullsLast(Comparator.naturalOrder())).thenComparingLong(Entry::sequence);
  private final PriorityQueue<Entry> buys=new PriorityQueue<>(BUYS); private final PriorityQueue<Entry> sells=new PriorityQueue<>(SELLS);
  private final ReentrantLock lock=new ReentrantLock(); private final AtomicLong sequence=new AtomicLong();
  public void add(TradingOrder order){lock.lock();try{Entry e=new Entry(order.getId(),order.getAccountId(),order.getSide(),order.getType(),order.getLimitPrice(),sequence.incrementAndGet(),order.remaining());(e.side()==Types.Side.BUY?buys:sells).add(e);}finally{lock.unlock();}}
  public Optional<Match> nextMatch(){lock.lock();try{Entry buy=buys.peek(),sell=sells.peek();if(buy==null||sell==null||buy.accountId().equals(sell.accountId())||!crosses(buy,sell))return Optional.empty();long quantity=Math.min(buy.remaining(),sell.remaining());BigDecimal price=executionPrice(buy,sell);return Optional.of(new Match(buy,sell,quantity,price));}finally{lock.unlock();}}
  public void apply(Match match,long executed){lock.lock();try{replaceHead(buys,match.buy(),executed);replaceHead(sells,match.sell(),executed);}finally{lock.unlock();}}
  public void discard(UUID orderId){lock.lock();try{buys.removeIf(e->e.orderId().equals(orderId));sells.removeIf(e->e.orderId().equals(orderId));}finally{lock.unlock();}}
  public int size(){lock.lock();try{return buys.size()+sells.size();}finally{lock.unlock();}}
  private static void replaceHead(PriorityQueue<Entry> queue,Entry expected,long amount){Entry found=queue.poll();if(found==null||!found.orderId().equals(expected.orderId()))throw new IllegalStateException("Order book head changed");long left=found.remaining()-amount;if(left>0)queue.add(found.withRemaining(left));}
  static boolean crosses(Entry buy,Entry sell){if(buy.type()==Types.OrderType.MARKET||sell.type()==Types.OrderType.MARKET)return !(buy.type()==Types.OrderType.MARKET&&sell.type()==Types.OrderType.MARKET);return buy.price().compareTo(sell.price())>=0;}
  static BigDecimal executionPrice(Entry buy,Entry sell){if(buy.type()==Types.OrderType.MARKET)return sell.price();if(sell.type()==Types.OrderType.MARKET)return buy.price();return buy.sequence()<sell.sequence()?buy.price():sell.price();}
}

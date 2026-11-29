package com.tradecore.trading;

import com.tradecore.api.Exceptions;
import com.tradecore.domain.*;
import com.tradecore.event.DomainEventService;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class MatchingEngine {
  private final TradingOrderRepository orders; private final TradeExecutionService executions; private final ThreadPoolExecutor workers;
  private final ConcurrentHashMap<UUID,OrderBook> books=new ConcurrentHashMap<>(); private final ConcurrentHashMap<UUID,SerialExecutor> lanes=new ConcurrentHashMap<>();
  public MatchingEngine(TradingOrderRepository orders,TradeExecutionService executions,@Value("${tradecore.processing.threads:8}")int threads,@Value("${tradecore.processing.queue-capacity:1000}")int capacity){this.orders=orders;this.executions=executions;this.workers=new ThreadPoolExecutor(threads,threads,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(capacity),r->{Thread t=new Thread(r,"matching-worker");t.setDaemon(false);return t;},new ThreadPoolExecutor.AbortPolicy());}
  @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
  public void accepted(DomainEventService.OrderAccepted event){submit(event.instrumentId(),()->process(event.orderId(),event.instrumentId()));}
  public CompletableFuture<Void> submit(UUID instrumentId,Runnable task){CompletableFuture<Void> future=new CompletableFuture<>();try{lanes.computeIfAbsent(instrumentId,k->new SerialExecutor(workers)).execute(()->{try{task.run();future.complete(null);}catch(Throwable t){future.completeExceptionally(t);}});}catch(RejectedExecutionException e){throw new Exceptions.Overloaded("Matching queue is full");}return future;}
  private void process(UUID orderId,UUID instrumentId){TradingOrder order=orders.findById(orderId).orElse(null);if(order==null||order.getStatus()!=Types.OrderStatus.ACCEPTED)return;OrderBook book=books.computeIfAbsent(instrumentId,k->new OrderBook());book.add(order);while(true){Optional<OrderBook.Match> candidate=book.nextMatch();if(candidate.isEmpty())return;TradeExecutionService.Result result=executions.execute(candidate.get());if(result==TradeExecutionService.Result.EXECUTED)book.apply(candidate.get(),candidate.get().quantity());else{book.discard(candidate.get().buy().orderId());book.discard(candidate.get().sell().orderId());}}}
  public int bookSize(UUID instrumentId){return Optional.ofNullable(books.get(instrumentId)).map(OrderBook::size).orElse(0);}
  @PreDestroy public void close(){workers.shutdown();try{if(!workers.awaitTermination(10,TimeUnit.SECONDS))workers.shutdownNow();}catch(InterruptedException e){workers.shutdownNow();Thread.currentThread().interrupt();}}
  static final class SerialExecutor implements Executor {
    private final Executor executor; private final ArrayDeque<Runnable> tasks=new ArrayDeque<>(); private final AtomicBoolean running=new AtomicBoolean();
    SerialExecutor(Executor executor){this.executor=executor;}
    public synchronized void execute(Runnable command){tasks.add(()->{try{command.run();}finally{scheduleNext();}});if(running.compareAndSet(false,true))schedule();}
    private synchronized void scheduleNext(){if(tasks.isEmpty()){running.set(false);if(!tasks.isEmpty()&&running.compareAndSet(false,true))schedule();}else schedule();}
    private void schedule(){Runnable next=tasks.poll();if(next!=null)executor.execute(next);}
  }
}

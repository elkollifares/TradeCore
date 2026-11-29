package com.tradecore.domain;
import jakarta.persistence.LockModeType; import org.springframework.data.domain.*; import org.springframework.data.jpa.repository.*; import org.springframework.data.repository.query.Param; import java.util.*;
public interface TradingOrderRepository extends JpaRepository<TradingOrder,UUID>{
  Optional<TradingOrder> findByAccountIdAndIdempotencyKey(UUID accountId,String key); Page<TradingOrder> findByAccountId(UUID accountId,Pageable pageable); Page<TradingOrder> findByStatus(Types.OrderStatus status,Pageable pageable);
  @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select o from TradingOrder o where o.id=:id") Optional<TradingOrder> lockById(@Param("id")UUID id);
  List<TradingOrder> findByStatusInOrderByCreatedAtAsc(Collection<Types.OrderStatus> statuses);
}

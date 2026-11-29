package com.tradecore.domain;
import jakarta.persistence.LockModeType; import org.springframework.data.jpa.repository.*; import org.springframework.data.repository.query.Param; import java.util.*;
public interface PositionRepository extends JpaRepository<Position,UUID>{
  Optional<Position> findByAccountIdAndInstrumentId(UUID accountId,UUID instrumentId); List<Position> findByAccountId(UUID accountId);
  @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select p from Position p where p.accountId=:account and p.instrumentId=:instrument") Optional<Position> lock(@Param("account")UUID account,@Param("instrument")UUID instrument);
}

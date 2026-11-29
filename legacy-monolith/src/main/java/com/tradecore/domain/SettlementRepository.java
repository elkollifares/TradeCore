package com.tradecore.domain;
import jakarta.persistence.LockModeType; import org.springframework.data.jpa.repository.*; import org.springframework.data.repository.query.Param; import java.util.*;
public interface SettlementRepository extends JpaRepository<Settlement,UUID>{Optional<Settlement> findByTradeId(UUID tradeId); @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select s from Settlement s where s.tradeId=:tradeId") Optional<Settlement> lockByTradeId(@Param("tradeId")UUID tradeId);}

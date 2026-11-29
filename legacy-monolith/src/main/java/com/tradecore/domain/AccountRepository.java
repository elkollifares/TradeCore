package com.tradecore.domain;
import jakarta.persistence.LockModeType; import org.springframework.data.jpa.repository.*; import org.springframework.data.repository.query.Param; import java.util.*;
public interface AccountRepository extends JpaRepository<Account,UUID>{
  List<Account> findByOwnerId(UUID ownerId);
  @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select a from Account a where a.id=:id") Optional<Account> lockById(@Param("id") UUID id);
}

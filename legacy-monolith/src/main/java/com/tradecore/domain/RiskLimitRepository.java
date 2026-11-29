package com.tradecore.domain;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface RiskLimitRepository extends JpaRepository<RiskLimit,UUID>{Optional<RiskLimit> findByAccountId(UUID accountId);}

package com.tradecore.domain;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface TradeRepository extends JpaRepository<Trade,UUID>{List<Trade> findByBuyerAccountIdOrSellerAccountIdOrderByCreatedAtDesc(UUID buyer,UUID seller);}

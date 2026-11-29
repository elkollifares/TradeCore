package com.tradecore.domain;
import org.springframework.data.domain.Pageable; import org.springframework.data.jpa.repository.*; import java.util.*;
public interface OutboxEventRepository extends JpaRepository<OutboxEvent,UUID>{List<OutboxEvent> findByPublishedAtIsNullOrderByCreatedAtAsc(Pageable pageable);}

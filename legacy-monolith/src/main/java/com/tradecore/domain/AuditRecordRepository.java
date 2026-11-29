package com.tradecore.domain;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface AuditRecordRepository extends JpaRepository<AuditRecord,UUID>{}

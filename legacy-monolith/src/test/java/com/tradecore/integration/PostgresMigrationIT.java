package com.tradecore.integration;

import org.flywaydb.core.Flyway; import org.junit.jupiter.api.Test; import org.testcontainers.containers.PostgreSQLContainer; import org.testcontainers.junit.jupiter.*; import static org.assertj.core.api.Assertions.*;

@Testcontainers(disabledWithoutDocker=true)
class PostgresMigrationIT {
  @Container static PostgreSQLContainer<?> postgres=new PostgreSQLContainer<>("postgres:16.6-alpine");
  @Test void migrationsApplyToRealPostgresql(){Flyway flyway=Flyway.configure().dataSource(postgres.getJdbcUrl(),postgres.getUsername(),postgres.getPassword()).load();var result=flyway.migrate();assertThat(result.success).isTrue();assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(1);}
}

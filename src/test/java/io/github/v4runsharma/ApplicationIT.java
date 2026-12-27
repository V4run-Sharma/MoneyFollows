package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ApplicationIT {

  @Autowired
  JdbcTemplate jdbc;

  @Test
  void startsOnPostgres18WithTheSchemaBuiltByFlyway() {
    assertThat(jdbc.queryForObject("SHOW server_version", String.class)).startsWith("18");
    assertThat(jdbc.queryForObject(
        "SELECT count(*) FROM flyway_schema_history WHERE success", Integer.class))
        .isPositive();
  }

  @Test
  void stopsWaitingForLocksAfterFiveSeconds() {
    assertThat(jdbc.queryForObject("SHOW lock_timeout", String.class)).isEqualTo("5s");
  }

}

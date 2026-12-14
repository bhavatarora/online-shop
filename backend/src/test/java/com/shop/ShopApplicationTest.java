package com.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The application starts. */
@ShopTest
class ShopApplicationTest {

  @Autowired HealthEndpoint healthEndpoint;
  @Autowired JdbcClient jdbcClient;

  @Test
  void startsAndReportsHealthy() {
    assertThat(healthEndpoint.health().getStatus()).isEqualTo(Status.UP);
  }

  @Test
  void usesTheTestDatabaseAsTheAppUser() {
    assertThat(jdbcClient.sql("select current_database()").query(String.class).single()).isEqualTo("shop_test");
    assertThat(jdbcClient.sql("select current_user").query(String.class).single()).isEqualTo("shop_app");
  }
}

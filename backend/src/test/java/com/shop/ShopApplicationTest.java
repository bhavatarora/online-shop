package com.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class ShopApplicationTest {

    @Autowired HealthEndpoint health;
    @Autowired JdbcClient jdbc;

    @Test
    void startsAndReportsHealthy() {
        assertThat(health.health().getStatus()).isEqualTo(Status.UP);
    }

    @Test
    void usesTheTestDatabaseAsTheAppUser() {
        assertThat(jdbc.sql("select current_database()").query(String.class).single()).isEqualTo("shop_test");
        assertThat(jdbc.sql("select current_user").query(String.class).single()).isEqualTo("shop_app");
    }
}

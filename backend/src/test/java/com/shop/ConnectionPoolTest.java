package com.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * LLD section 7: connection pool. With every connection busy, a request waits for the connection timeout and then
 * gets 503 TRY_AGAIN. This test uses a pool of one and a short timeout; the real values are checked below.
 */
@ShopTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "spring.datasource.hikari.maximum-pool-size=1",
    "spring.datasource.hikari.minimum-idle=1",
    "spring.datasource.hikari.connection-timeout=300"})
class ConnectionPoolTest {

  @Autowired MockMvc mvc;
  @Autowired DataSource dataSource;
  @Autowired ApplicationContext context;

  @Test
  void busyPoolAnswersTryAgain() throws Exception {
    try (Connection busy = dataSource.getConnection()) {
      assertThat(busy.isValid(1)).isTrue();
      mvc.perform(get("/api/v1/shop-info"))
          .andExpect(status().isServiceUnavailable())
          .andExpect(jsonPath("$.code").value("TRY_AGAIN"));
    }
    mvc.perform(get("/api/v1/shop-info")).andExpect(status().isOk());
  }

  @Test
  void openInViewIsOff() {
    assertThat(context.getEnvironment().getProperty("spring.jpa.open-in-view")).isEqualTo("false");
    assertThat(context.getBeanNamesForType(
        org.springframework.orm.jpa.support.OpenEntityManagerInViewInterceptor.class)).isEmpty();
  }

  @Test
  void configuredPoolValues() {
    // The values from application.yml, without the overrides of this test.
    var yml = new org.springframework.boot.env.YamlPropertySourceLoader();
    try {
      var source = yml.load("app", new org.springframework.core.io.ClassPathResource("application.yml")).getFirst();
      assertThat(source.getProperty("spring.datasource.hikari.minimum-idle")).hasToString("${DB_POOL_MIN:10}");
      assertThat(source.getProperty("spring.datasource.hikari.maximum-pool-size")).hasToString("${DB_POOL_MAX:20}");
      assertThat(source.getProperty("spring.datasource.hikari.connection-timeout")).hasToString("5000");
    } catch (java.io.IOException e) {
      throw new AssertionError(e);
    }
    assertThat(dataSource).isInstanceOf(HikariDataSource.class);
  }
}

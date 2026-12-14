package com.shop;

import javax.sql.DataSource;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * LLD section 10: backend tests use the real PostgreSQL database {@code shop_test}, which Flyway empties and
 * rebuilds at the start. They refuse to run on a database with any other name. Also gives tests a clock they can
 * move forward.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestDatabaseConfig {

  public static final String TEST_DATABASE = "shop_test";

  @Bean
  @Primary
  TestClock testClock() {
    return new TestClock();
  }

  @Bean
  FlywayMigrationStrategy cleanAndMigrateTestDatabase(DataSource dataSource) {
    return flyway -> {
      String database = JdbcClient.create(dataSource).sql("select current_database()").query(String.class).single();
      if (!TEST_DATABASE.equals(database)) {
        throw new IllegalStateException("Tests refuse to run on the database '" + database + "'; only " + TEST_DATABASE);
      }
      String flywayDatabase = JdbcClient.create(flyway.getConfiguration().getDataSource())
          .sql("select current_database()").query(String.class).single();
      if (!TEST_DATABASE.equals(flywayDatabase)) {
        throw new IllegalStateException("Flyway would clean '" + flywayDatabase + "'; only " + TEST_DATABASE);
      }
      flyway.clean();
      flyway.migrate();
    };
  }
}

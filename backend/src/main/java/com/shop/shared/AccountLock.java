package com.shop.shared;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Changes of a customer's cart and orders happen one after the other, until the end of the transaction. */
@Component
public class AccountLock {

  private final JdbcClient jdbcClient;

  AccountLock(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void lock(UUID accountId) {
    jdbcClient.sql("select 1 from (select pg_advisory_xact_lock(hashtextextended(:accountId, 0))) l")
        .param("accountId", accountId.toString()).query(Integer.class).single();
  }
}

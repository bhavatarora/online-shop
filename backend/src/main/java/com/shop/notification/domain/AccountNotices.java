package com.shop.notification.domain;

import com.shop.notification.NotificationsApi;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountNotices implements NotificationsApi {

  private final JdbcClient jdbcClient;

  AccountNotices(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void forget(UUID accountId) {
    jdbcClient.sql("""
            delete from notification.message_delivery
            where notification_id in (select id from notification.notification where account_id = :accountId)""")
        .param("accountId", accountId).update();
    jdbcClient.sql("delete from notification.notification where account_id = :accountId").param("accountId", accountId).update();
    jdbcClient.sql("delete from notification.stock_alert where account_id = :accountId").param("accountId", accountId).update();
  }
}

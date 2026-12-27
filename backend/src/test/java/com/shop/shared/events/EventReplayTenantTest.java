package com.shop.shared.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.shop.ShopTest;
import com.shop.TestOrders;
import com.shop.orders.OrderNotice;
import com.shop.shared.Ids;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

/** Replaying a stored event sets the tenant from the event itself, so it changes only that shop's data. */
@ShopTest
class EventReplayTenantTest {

  private static final String LISTENER = "com.shop.notification.domain.OrderNoticeListener.on(com.shop.orders.OrderNotice)";

  @Autowired JdbcClient jdbcClient;
  @Autowired TenantDirectory tenantDirectory;
  @Autowired EventMaintenance eventMaintenance;

  private final JsonMapper jsonMapper = JsonMapper.builder().build();
  private TenantInfo second;
  private UUID accountId;
  private UUID orderId;
  private UUID eventId;
  private String eventPattern;

  @AfterEach
  void cleanUp() {
    if (second == null) {
      return;
    }
    TenantContext.run(second, () -> {
      if (eventPattern != null) {
        jdbcClient.sql("delete from event_publication where serialized_event like :pattern")
            .param("pattern", eventPattern).update();
      }
      if (accountId != null) {
        jdbcClient.sql("""
                delete from notification.message_delivery
                where notification_id in (select id from notification.notification where account_id = :account)""")
            .param("account", accountId).update();
        jdbcClient.sql("delete from notification.notification where account_id = :account")
            .param("account", accountId).update();
      }
      if (orderId != null) {
        jdbcClient.sql("delete from orders.order_item where order_id = :order").param("order", orderId).update();
        jdbcClient.sql("delete from orders.order_history where order_id = :order").param("order", orderId).update();
        jdbcClient.sql("delete from orders.customer_order where id = :order").param("order", orderId).update();
      }
      if (accountId != null) {
        jdbcClient.sql("delete from customer.account where id = :account").param("account", accountId).update();
      }
    });
  }

  @Test
  void replayRunsUnderTheEventTenantAndLeavesOtherShopsUntouched() {
    second = tenantDirectory.resolve("second.test").orElseThrow();
    TenantContext.run(second, () -> {
      accountId = Ids.newId();
      jdbcClient.sql("insert into customer.account (id, name, source) values (:id, 'Test customer', 'ADMIN')")
          .param("id", accountId).update();
      TestOrders.TestOrder order = TestOrders.create(jdbcClient, 1_000, accountId);
      orderId = order.id();
      eventId = Ids.newId();
      OrderNotice notice = new OrderNotice(eventId, OrderNotice.Type.CONFIRMED, orderId, order.number(), accountId,
          true, OrderNotice.Payment.ONLINE, 1_000, 0, null, null, List.of(new OrderNotice.Line("Shirt", "M", "Blue", 1)),
          second.id());
      eventPattern = "%\"eventId\":\"" + eventId + "\"%";
      jdbcClient.sql("""
              insert into event_publication (id, listener_id, event_type, serialized_event, publication_date,
                last_resubmission_date, tenant_id)
              values (:id, :listener, :type, :event, now() - interval '10 minutes',
                now() - interval '10 minutes', :tenant)""")
          .param("id", Ids.newId()).param("listener", LISTENER).param("type", OrderNotice.class.getName())
          .param("event", jsonMapper.writeValueAsString(notice)).param("tenant", second.id()).update();
    });

    eventMaintenance.repeatUnfinished();

    await().atMost(Duration.ofSeconds(10)).until(() -> TenantContext.call(second, () ->
        jdbcClient.sql("select count(*) from notification.notification where event_key = :key")
            .param("key", eventId + ":CUSTOMER").query(Long.class).single() == 1)
        && jdbcClient.sql("""
            select count(*) from event_publication
            where serialized_event like :pattern and completion_date is null""")
        .param("pattern", eventPattern).query(Long.class).single() == 0);

    assertThat(TenantContext.call(second, () -> jdbcClient.sql(
            "select count(*) from notification.notification where event_key = :key")
        .param("key", eventId + ":CUSTOMER").query(Long.class).single())).isEqualTo(1);
    assertThat(jdbcClient.sql("select count(*) from notification.notification where event_key = :key")
        .param("key", eventId + ":CUSTOMER").query(Long.class).single()).isZero();
  }
}

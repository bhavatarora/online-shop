package com.shop;

import static org.awaitility.Awaitility.await;

import com.shop.shared.Ids;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Orders as rows only, for tests of the modules that an order uses. */
public final class TestOrders {

  public record TestOrder(UUID id, UUID accountId, String number) {}

  private TestOrders() {}

  public static TestOrder create(JdbcClient jdbcClient, long totalPaise) {
    UUID account = Ids.newId();
    jdbcClient.sql("insert into customer.account (id, name, source) values (:id, 'Test customer', 'ADMIN')")
        .param("id", account).update();
    return create(jdbcClient, totalPaise, account);
  }

  public static TestOrder create(JdbcClient jdbcClient, long totalPaise, UUID account) {
    UUID order = Ids.newId();
    String number = "T" + order.toString().substring(19).replace("-", "");
    jdbcClient.sql("""
            insert into orders.customer_order (id, order_number, account_id, source, status, payment_method,
              items_total_paise, delivery_charge_paise, total_paise, ship_name, ship_phone, ship_line1, ship_city,
              ship_state, ship_pin_code, returns_accepted, return_days, return_reasons, return_policy_text,
              reservation_id, checkout_key)
            values (:id, :number, :account, 'WEBSITE', 'CONFIRMED', 'ONLINE', :total, 0, :total, 'x', '+919876500001', 'x',
              'x', 'KARNATAKA', '560038', true, 7, '{DEFECTIVE}', 'x', :id, :id)""")
        .param("id", order).param("number", number.substring(0, Math.min(20, number.length()))).param("account", account)
        .param("total", totalPaise).update();
    return new TestOrder(order, account, number.substring(0, Math.min(20, number.length())));
  }

  /** So the order module sees the payment as the order's own when it succeeds, and does not refund it as a second one. */
  public static void belongsTo(JdbcClient jdbcClient, UUID paymentId, TestOrder order) {
    jdbcClient.sql("update orders.customer_order set payment_id = :paymentId where id = :id")
        .param("paymentId", paymentId).param("id", order.id()).update();
  }

  /** Events are handled in the background; what they still want to change must not be deleted under them. */
  public static void eventsDone(JdbcClient jdbcClient) {
    await().atMost(Duration.ofSeconds(10)).until(() -> jdbcClient
        .sql("select count(*) from event_publication where completion_date is null").query(Long.class).single() == 0);
  }

  public static void deleteAll(JdbcClient jdbcClient) {
    eventsDone(jdbcClient);
    // Notices point to their orders, so they go first.
    for (String table : List.of("notification.message_delivery", "notification.notification", "delivery.shipment_history", "delivery.shipment", "payments.refund_history",
        "payments.refund", "payments.provider_message", "payments.payment_history", "payments.payment",
        "orders.customer_order")) {
      jdbcClient.sql("delete from " + table).update();
    }
    jdbcClient.sql("delete from customer.account where name = 'Test customer'").update();
  }
}

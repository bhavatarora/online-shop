package com.shop.flows;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.TestClock;
import com.shop.TestOrders;
import com.shop.shared.Ids;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.json.JsonMapper;

/** Ravi deletes his account: refused while anything is open, and afterwards nothing personal is left. */
@ShopTest
@AutoConfigureMockMvc
class AccountDeletionTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired TestClock testClock;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser ravi;
  Browser admin;
  UUID shirt;
  UUID cap;
  UUID ravisAccount;
  String address;

  @BeforeEach
  void raviHasAnAddressAndACart() throws Exception {
    shirt = variant("Shirt", 84_900, 10);
    cap = variant("Cap", 20_000, 0);
    jdbcClient.sql("insert into delivery.service_area (pin_code, active) values ('560038', true)").update();
    ravi = new Browser(mockMvc);
    ravi.login("ravi");
    admin = new Browser(mockMvc);
    admin.login("admin");
    ravisAccount = account("ravi@example.com");
    address = at(send(ravi, HttpMethod.POST, "/addresses", Map.of("recipientName", "Ravi Kumar", "phone", "9876500001",
        "line1", "12 Main Road", "city", "Bengaluru", "state", "KARNATAKA", "pinCode", "560038"), null), "$.id");
  }

  @AfterEach
  void cleanUp() {
    testClock.reset();
    TestOrders.eventsDone(jdbcClient);
    for (String table : List.of("notification.stock_alert", "orders.return_history", "orders.return_item", "orders.return_case",
        "orders.order_item", "orders.order_history")) {
      jdbcClient.sql("delete from " + table).update();
    }
    TestOrders.deleteAll(jdbcClient);
    for (String table : List.of("payments.simulator_payment", "delivery.service_area", "customer.address", "cart.cart_item",
        "inventory.stock_movement", "inventory.stock_reservation", "inventory.stock_level", "catalogue.product_variant",
        "catalogue.product", "event_publication")) {
      jdbcClient.sql("delete from " + table).update();
    }
  }

  private UUID variant(String name, long price, int onHand) {
    UUID id = Ids.newId();
    jdbcClient.sql("""
            insert into catalogue.product (id, name, slug, description, keywords, search_text, mrp_paise, discount_percent,
              price_paise, status, updated_by)
            values (:id, :name, :slug, 'x', '', 'x', 100000, 0, :price, 'PUBLISHED', :id)""")
        .param("id", id).param("name", name).param("slug", id.toString()).param("price", price).update();
    jdbcClient.sql("insert into catalogue.product_variant (id, product_id, sku, active) values (:id, :id, :sku, true)")
        .param("id", id).param("sku", "SKU-" + name).update();
    jdbcClient.sql("insert into inventory.stock_level (variant_id, on_hand, reserved) values (:id, :onHand, 0)")
        .param("id", id).param("onHand", onHand).update();
    return id;
  }

  private UUID account(String email) {
    return jdbcClient.sql("select id from customer.account where contact_email = :e").param("e", email)
        .query(UUID.class).single();
  }

  private MvcResult send(Browser browser, HttpMethod method, String path, Object body, UUID key) throws Exception {
    var request = MockMvcRequestBuilders.request(method, "/api/v1" + path).contentType("application/json");
    if (body != null) {
      request.content(jsonMapper.writeValueAsString(body));
    }
    if (key != null) {
      request.header("Idempotency-Key", key.toString());
    }
    return browser.perform(method == HttpMethod.GET ? request : browser.withCsrf(request));
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
  }

  private MvcResult delete(Browser browser) throws Exception {
    return send(browser, HttpMethod.DELETE, "/account", null, null);
  }

  private static void assertError(MvcResult r, int status, String code) throws Exception {
    assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(status);
    assertThat(AccountDeletionTest.<String>at(r, "$.code")).isEqualTo(code);
  }

  private String placedCash() throws Exception {
    send(ravi, HttpMethod.PUT, "/cart/items/" + shirt, Map.of("quantity", 1), null);
    Map<String, Object> form = new HashMap<>(Map.of("addressId", address, "paymentMethod", "COD", "expectedTotalPaise", 0));
    form.put("expectedTotalPaise", at(send(ravi, HttpMethod.POST, "/checkout/quote", form, null), "$.totalPaise"));
    String number = at(send(ravi, HttpMethod.POST, "/orders", form, UUID.randomUUID()), "$.orderNumber");
    TestOrders.eventsDone(jdbcClient);
    return number;
  }

  private void adminDoes(String number, String action, Object body) throws Exception {
    assertThat(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/" + action, body, null).getResponse().getStatus())
        .isEqualTo(200);
  }

  private long count(String sql) {
    return jdbcClient.sql(sql).param("a", ravisAccount).query(Long.class).single();
  }

  @Test
  void anOpenOrderOrReturnKeepsTheAccount() throws Exception {
    String number = placedCash();
    assertError(delete(ravi), 409, "ACCOUNT_HAS_OPEN_ORDERS");
    adminDoes(number, "confirm", null);
    adminDoes(number, "pack", null);
    adminDoes(number, "book", Map.of("courierName", "Delhivery", "trackingNumber", "DL1"));
    adminDoes(number, "ship", Map.of("pickedUpAt", Instant.now().minusSeconds(60).toString()));
    assertError(delete(ravi), 409, "ACCOUNT_HAS_OPEN_ORDERS");
    adminDoes(number, "deliver", Map.of("deliveredOn", LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()));
    String item = at(admin.get("/api/v1/admin/orders/" + number), "$.items[0].id");
    UUID returnId = UUID.randomUUID();
    assertThat(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", Map.of("reason", "DEFECTIVE",
        "reportedOn", LocalDate.now(ZoneId.of("Asia/Kolkata")).toString(),
        "items", List.of(Map.of("orderItemId", item, "quantity", 1))), returnId).getResponse().getStatus()).isEqualTo(200);
    assertError(delete(ravi), 409, "ACCOUNT_HAS_OPEN_ORDERS");
    send(admin, HttpMethod.POST, "/admin/returns/" + returnId + "/reject", Map.of("reason", "Used"), null);
    assertThat(delete(ravi).getResponse().getStatus()).isEqualTo(204);
  }

  @Test
  void aPaidOrderThatWasNotDeliveredIsOpenUntilItIsRefunded() throws Exception {
    String number = placedCash();
    jdbcClient.sql("""
            update orders.customer_order set status = 'NOT_DELIVERED', expires_at = null where order_number = :n""")
        .param("n", number).update();
    jdbcClient.sql("update payments.payment set status = 'COLLECTED' where order_number = :n").param("n", number).update();
    assertError(delete(ravi), 409, "ACCOUNT_HAS_OPEN_ORDERS");
    jdbcClient.sql("update payments.payment set status = 'NOT_COLLECTED' where order_number = :n").param("n", number).update();
    assertThat(delete(ravi).getResponse().getStatus()).isEqualTo(204);
  }

  @Test
  void deletingTakesEverythingPersonalAndKeepsTheOrders() throws Exception {
    String number = placedCash();
    UUID orderId = jdbcClient.sql("select id from orders.customer_order where order_number = :n").param("n", number)
        .query(UUID.class).single();
    send(admin, HttpMethod.POST, "/admin/orders/" + number + "/cancel", Map.of("note", "Out of stock"), null);
    TestOrders.eventsDone(jdbcClient);
    send(ravi, HttpMethod.PUT, "/cart/items/" + shirt, Map.of("quantity", 2), null);
    send(ravi, HttpMethod.PUT, "/stock-alerts/" + cap, null, null);
    Browser ravisPhone = new Browser(mockMvc);
    ravisPhone.login("ravi");
    assertThat(count("select count(*) from notification.notification where account_id = :a")).isPositive();

    assertThat(delete(ravi).getResponse().getStatus()).isEqualTo(204);

    for (String table : List.of("customer.address", "cart.cart_item", "notification.notification", "notification.stock_alert")) {
      assertThat(count("select count(*) from " + table + " where account_id = :a")).as(table).isZero();
    }
    assertThat(jdbcClient.sql("""
            select coalesce(name, '-') || coalesce(contact_email, '-') || coalesce(phone, '-') || (deleted_at is not null)
            from customer.account where id = :a""").param("a", ravisAccount).query(String.class).single())
        .isEqualTo("---true");
    assertThat(jdbcClient.sql("select u.status || ' ' || (select count(*) from identity.login_method m where m.user_id = u.id)"
            + " from identity.app_user u where u.account_id = :a").param("a", ravisAccount).query(String.class).single())
        .isEqualTo("DELETED 0");
    assertThat(jdbcClient.sql("""
            select h.action from identity.user_history h join identity.app_user u on u.id = h.user_id
            where u.account_id = :a""").param("a", ravisAccount).query(String.class).list()).containsExactly("DELETED");
    assertThat(count("select count(*) from spring_session s join identity.app_user u on u.account_id = :a"
        + " where s.principal_name = u.id::text")).isZero();
    // The order and its payment stay, for the shop's records.
    assertThat(jdbcClient.sql("select account_id from orders.customer_order where id = :id").param("id", orderId)
        .query(UUID.class).single()).isEqualTo(ravisAccount);
    assertThat(count("select count(*) from payments.payment where account_id = :a")).isEqualTo(1);

    // Logged out everywhere; the same Google login later starts a new, empty account.
    assertThat(JsonPath.<Boolean>read(ravi.get("/api/v1/me").getResponse().getContentAsString(), "$.loggedIn")).isFalse();
    assertThat(JsonPath.<Boolean>read(ravisPhone.get("/api/v1/me").getResponse().getContentAsString(), "$.loggedIn")).isFalse();
    Browser again = new Browser(mockMvc);
    again.login("ravi");
    assertThat(account("ravi@example.com")).isNotEqualTo(ravisAccount);
    assertThat(AccountDeletionTest.<List<?>>at(again.get("/api/v1/orders"), "$.items")).isEmpty();
    assertThat(AccountDeletionTest.<List<?>>at(again.get("/api/v1/addresses"), "$")).isEmpty();
  }

  @Test
  void adminsCannotDeleteTheirAccountAndEveryoneNeedsARecentLogin() throws Exception {
    assertError(delete(admin), 403, "FORBIDDEN");
    for (int i = 0; i < 4; i++) {
      testClock.advance(Duration.ofSeconds(90));
      ravi.get("/api/v1/account");
    }
    assertError(delete(ravi), 403, "RECENT_LOGIN_REQUIRED");
    assertError(delete(new Browser(mockMvc)), 401, "LOGIN_REQUIRED");
    assertThat(count("select count(*) from customer.address where account_id = :a")).isEqualTo(1);
  }
}

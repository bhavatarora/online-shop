package com.shop.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.RecordingMailSender;
import com.shop.ShopTest;
import com.shop.TestClock;
import com.shop.TestOrders;
import com.shop.orders.OrderNotice;
import com.shop.shared.Ids;
import com.shop.shared.TenantContext;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Ravi orders; Ravi and the shop are told once per event, by notice and email, and their open browsers hear of it. */
@ShopTest
@AutoConfigureMockMvc
class NotificationsTest {

  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired TestClock testClock;
  @Autowired RecordingMailSender recordingMailSender;
  @Autowired Emails emails;
  @Autowired LiveUpdates liveUpdates;
  @Autowired StockAlerts stockAlerts;
  @Autowired OrderNoticeListener orderNoticeListener;
  @Autowired TransactionTemplate transactionTemplate;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser ravi;
  Browser admin;
  UUID shirt;
  UUID ravisAccount;
  String address;

  @BeforeEach
  void raviHasAnAddressAndTheAdminIsLoggedIn() throws Exception {
    recordingMailSender.reset();
    shirt = variant("Shirt", 84_900, 10);
    jdbcClient.sql("insert into delivery.service_area (pin_code, active) values ('560038', true)").update();
    ravi = new Browser(mockMvc);
    ravi.login("ravi");
    admin = new Browser(mockMvc);
    admin.login("admin");
    ravisAccount = jdbcClient.sql("select id from customer.account where contact_email = 'ravi@example.com'")
        .query(UUID.class).single();
    address = at(send(ravi, HttpMethod.POST, "/addresses", Map.of("recipientName", "Ravi Kumar", "phone", "9876500001",
        "line1", "12 Main Road", "city", "Bengaluru", "state", "KARNATAKA", "pinCode", "560038"), null), "$.id");
  }

  @AfterEach
  void cleanUp() {
    liveUpdates.closeAll();
    testClock.reset();
    recordingMailSender.reset();
    TestOrders.eventsDone(jdbcClient);
    for (String table : List.of("notification.stock_alert", "orders.order_item", "orders.order_history")) {
      jdbcClient.sql("delete from " + table).update();
    }
    TestOrders.deleteAll(jdbcClient);
    jdbcClient.sql("delete from customer.account where source = 'ADMIN'").update();
    for (String table : List.of("payments.simulator_payment", "delivery.service_area", "customer.address", "cart.cart_item",
        "inventory.stock_movement", "inventory.stock_reservation", "inventory.stock_level", "catalogue.product_variant",
        "catalogue.product", "event_publication")) {
      jdbcClient.sql("delete from " + table).update();
    }
  }

  // Helpers

  private UUID variant(String name, long price, int onHand) {
    UUID id = Ids.newId();
    jdbcClient.sql("""
            insert into catalogue.product (id, name, slug, description, keywords, search_text, mrp_paise, discount_percent,
              price_paise, status, updated_by)
            values (:id, :name, :slug, 'x', '', 'x', 100000, 0, :price, 'PUBLISHED', :id)""")
        .param("id", id).param("name", name).param("slug", "slug-" + name.toLowerCase()).param("price", price).update();
    jdbcClient.sql("insert into catalogue.product_variant (id, product_id, sku, active) values (:id, :id, :sku, true)")
        .param("id", id).param("sku", "SKU-" + name).update();
    jdbcClient.sql("insert into inventory.stock_level (variant_id, on_hand, reserved) values (:id, :onHand, 0)")
        .param("id", id).param("onHand", onHand).update();
    return id;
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

  private MvcResult ok(MvcResult r) throws Exception {
    assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isIn(200, 201, 204);
    return r;
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
  }

  /** Ravi orders 2 shirts; the order number. */
  private String placed(String method) throws Exception {
    send(ravi, HttpMethod.PUT, "/cart/items/" + shirt, Map.of("quantity", 2), null);
    Map<String, Object> form = new HashMap<>(Map.of("addressId", address, "paymentMethod", method, "expectedTotalPaise", 0));
    form.put("expectedTotalPaise", at(send(ravi, HttpMethod.POST, "/checkout/quote", form, null), "$.totalPaise"));
    String number = at(ok(send(ravi, HttpMethod.POST, "/orders", form, UUID.randomUUID())), "$.orderNumber");
    TestOrders.eventsDone(jdbcClient);
    return number;
  }

  private void paid(String number) throws Exception {
    String attempt = jdbcClient.sql("select provider_order_ref from payments.payment where order_number = :n order by id desc limit 1")
        .param("n", number).query(String.class).single();
    long amount = jdbcClient.sql("select amount_paise from payments.payment where provider_order_ref = :ref")
        .param("ref", attempt).query(Long.class).single();
    byte[] body = jsonMapper.writeValueAsBytes(Map.of("eventId", UUID.randomUUID().toString(), "type", "PAYMENT_SUCCEEDED",
        "paymentRef", attempt, "amountPaise", amount));
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/payments/webhook/simulator").contentType("application/json")
        .header("X-Signature", HexFormat.of().formatHex(mac.doFinal(body))).content(body));
    TestOrders.eventsDone(jdbcClient);
  }

  private void adminDoes(String number, String action, Object body) throws Exception {
    ok(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/" + action, body, null));
    TestOrders.eventsDone(jdbcClient);
  }

  /** "TYPE: body" of the notices of an account, or of the admins with null, oldest first. */
  private List<String> notices(UUID accountId) {
    return jdbcClient.sql("select type || ': ' || body from notification.notification where "
            + (accountId == null ? "audience = 'ADMIN'" : "account_id = '" + accountId + "'") + " order by id")
        .query(String.class).list();
  }

  /** "recipient status" of the emails, oldest first. */
  private List<String> emailsInDatabase() {
    return jdbcClient.sql("select recipient || ' ' || status from notification.message_delivery order by id")
        .query(String.class).list();
  }

  // One notice per event

  @Test
  void aCashOrderTellsRaviAndTheShopOnceEach() throws Exception {
    String number = placed("COD");
    assertThat(notices(ravisAccount)).containsExactly("ORDER_PLACED: Thank you for your order " + number
        + ". We will contact you soon to confirm it. Amount to pay on delivery: ₹1,698.");
    assertThat(notices(null)).containsExactly("NEW_ORDER: Order " + number + " for ₹1,698, cash on delivery.");
    assertThat(emailsInDatabase()).containsExactly("ravi@example.com PENDING", "shop-owner@example.com PENDING");

    // The same event handled again changes nothing.
    UUID orderId = jdbcClient.sql("select id from orders.customer_order where order_number = :n").param("n", number)
        .query(UUID.class).single();
    String eventKey = jdbcClient.sql("select event_key from notification.notification where account_id = :a")
        .param("a", ravisAccount).query(String.class).single();
    OrderNotice again = new OrderNotice(UUID.fromString(eventKey.substring(0, 36)), OrderNotice.Type.PLACED, orderId, number,
        ravisAccount, true, OrderNotice.Payment.COD, 169_800, 0, null, null, List.of());
    transactionTemplate.executeWithoutResult(tx -> orderNoticeListener.on(again));
    transactionTemplate.executeWithoutResult(tx -> orderNoticeListener.on(again));
    assertThat(notices(ravisAccount)).hasSize(1);
    assertThat(notices(null)).hasSize(1);
    assertThat(emailsInDatabase()).hasSize(2);
  }

  @Test
  void everyStepOfTheOrderTellsRavi() throws Exception {
    String number = placed("COD");
    adminDoes(number, "confirm", null);
    adminDoes(number, "pack", null);
    adminDoes(number, "book", Map.of("courierName", "Delhivery", "trackingNumber", "DL123"));
    adminDoes(number, "ship", Map.of("pickedUpAt", Instant.now().minusSeconds(60).toString()));
    adminDoes(number, "deliver", Map.of("deliveredOn", LocalDate.now(INDIA).toString()));
    assertThat(notices(ravisAccount)).containsExactly(
        "ORDER_PLACED: Thank you for your order " + number + ". We will contact you soon to confirm it. Amount to pay on delivery: ₹1,698.",
        "ORDER_CONFIRMED: Your order " + number + " is confirmed. Please keep ₹1,698 ready for delivery.",
        "ORDER_SHIPPED: Your order " + number + " has been shipped with Delhivery. Tracking number: DL123.",
        "ORDER_DELIVERED: Your order " + number + " has been delivered. Thank you for shopping with us.");
    assertThat(notices(null)).hasSize(1); // only the new order
  }

  @Test
  void aPaidOrderThatIsCancelledSaysTheRefundIsOnItsWay() throws Exception {
    String number = placed("ONLINE");
    assertThat(notices(ravisAccount)).isEmpty(); // nothing until it is paid
    paid(number);
    assertThat(notices(ravisAccount)).containsExactly(
        "ORDER_PLACED: We have received your payment of ₹1,698. Your order " + number + " is confirmed.");
    assertThat(notices(null)).containsExactly("NEW_ORDER: Order " + number + " for ₹1,698, paid online.");
    ok(send(ravi, HttpMethod.POST, "/orders/" + number + "/cancel", null, null));
    TestOrders.eventsDone(jdbcClient);
    assertThat(notices(ravisAccount)).last().isEqualTo(
        "ORDER_CANCELLED: Your order " + number + " has been cancelled. Your refund of ₹1,698 is being processed.");
  }

  @Test
  void anUnpaidOrderReplacedByANewOneTellsNothingAndAnUnpaidCancellationSaysSo() throws Exception {
    placed("ONLINE");
    placed("ONLINE"); // replaces the first
    assertThat(notices(ravisAccount)).isEmpty();
    String cash = placed("COD");
    ok(send(ravi, HttpMethod.POST, "/orders/" + cash + "/cancel", null, null));
    TestOrders.eventsDone(jdbcClient);
    assertThat(notices(ravisAccount)).last().isEqualTo(
        "ORDER_CANCELLED: Your order " + cash + " has been cancelled. If any money was taken for it, it will be refunded.");
  }

  @Test
  void anOrderPaidDirectlyIsConfirmedAndItsRefundIsAnnouncedWhenSent() throws Exception {
    Map<String, Object> form = new HashMap<>();
    form.put("accountId", ravisAccount.toString());
    form.put("source", "PHONE");
    form.put("items", List.of(Map.of("variantId", shirt, "quantity", 1)));
    form.put("address", Map.of("recipientName", "Ravi Kumar", "phone", "9876500001", "line1", "12 Main Road",
        "city", "Bengaluru", "state", "KARNATAKA", "pinCode", "560038"));
    form.put("paymentMethod", "DIRECT");
    form.put("paymentReference", "UPI 1");
    form.put("overrideLimits", false);
    form.put("expectedTotalPaise", at(send(admin, HttpMethod.POST, "/admin/orders/quote",
        Map.of("items", form.get("items"), "pinCode", "560038"), null), "$.totalPaise"));
    MvcResult placed = ok(send(admin, HttpMethod.POST, "/admin/orders", form, UUID.randomUUID()));
    String number = at(placed, "$.orderNumber");
    TestOrders.eventsDone(jdbcClient);
    assertThat(notices(ravisAccount)).containsExactly(
        "ORDER_PLACED: We have received your payment of ₹849. Your order " + number + " is confirmed.");
    assertThat(notices(null)).isEmpty(); // the shop entered it itself

    String refund = at(ok(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/cancel", Map.of("note", "Asked"), null)),
        "$.refunds[0].id");
    ok(send(admin, HttpMethod.POST, "/admin/refunds/" + refund + "/sent", Map.of("transferReference", "NEFT 9"), null));
    TestOrders.eventsDone(jdbcClient);
    assertThat(notices(ravisAccount)).last().isEqualTo("REFUND_SENT: Your refund of ₹849 for order " + number
        + " has been sent. Your bank may take some time to show it.");
  }

  // Emails

  @Test
  void theEmailGreetsListsTheItemsAndGivesTheShopsContactButNoAddress() throws Exception {
    String number = placed("COD");
    emails.sendDue();
    assertThat(recordingMailSender.sent()).hasSize(2);
    SimpleMailMessage toRavi = recordingMailSender.sent().stream()
        .filter(m -> List.of(m.getTo()).contains("ravi@example.com")).findFirst().orElseThrow();
    assertThat(toRavi.getSubject()).isEqualTo("Order received · HappyBag");
    assertThat(toRavi.getFrom()).isEqualTo("shop@example.com");
    assertThat(toRavi.getText()).startsWith("Hello Ravi Kumar,").contains("Thank you for your order " + number)
        .contains("- 2 × Shirt").contains("http://localhost:3000/orders/" + number).contains("HappyBag")
        .doesNotContain("12 Main Road").doesNotContain("9876500001");
    assertThat(emailsInDatabase()).containsExactly("ravi@example.com SENT", "shop-owner@example.com SENT");
    emails.sendDue();
    assertThat(recordingMailSender.sent()).hasSize(2); // sent once
  }

  @Test
  void aFailingMailServerIsTriedAgainLaterAndGivenUpAfterSixAttempts() throws Exception {
    String number = placed("COD");
    jdbcClient.sql("delete from notification.message_delivery where recipient <> 'ravi@example.com'").update();
    recordingMailSender.failing(true);
    emails.sendDue();
    assertThat(emailsInDatabase()).containsExactly("ravi@example.com PENDING");
    assertThat(jdbcClient.sql("select attempts || ' ' || last_error from notification.message_delivery").query(String.class).single())
        .isEqualTo("1 MailSendException");
    emails.sendDue();
    assertThat(jdbcClient.sql("select attempts from notification.message_delivery").query(Integer.class).single())
        .as("not again before the wait").isEqualTo(1);
    for (Duration wait : List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2),
        Duration.ofHours(12))) {
      testClock.advance(wait.plusSeconds(1));
      emails.sendDue();
    }
    assertThat(emailsInDatabase()).containsExactly("ravi@example.com FAILED");
    testClock.reset(); // the waits added up to more than the test login lasts
    admin.login("admin");
    assertThat(JsonPath.<List<String>>read(admin.get("/api/v1/admin/orders/" + number).getResponse().getContentAsString(),
        "$.attention")).contains("MESSAGE_FAILED");

    String message = jdbcClient.sql("select id::text from notification.message_delivery").query(String.class).single();
    ok(send(admin, HttpMethod.POST, "/admin/messages/" + message + "/retry", null, null));
    assertThat(send(admin, HttpMethod.POST, "/admin/messages/" + message + "/retry", null, null).getResponse().getStatus())
        .isEqualTo(409);
    assertThat(send(admin, HttpMethod.POST, "/admin/messages/" + UUID.randomUUID() + "/retry", null, null).getResponse()
        .getStatus()).isEqualTo(404);
    recordingMailSender.failing(false);
    emails.sendDue();
    assertThat(emailsInDatabase()).containsExactly("ravi@example.com SENT");
  }

  // The bell

  @Test
  void theBellShowsOnlyOnesOwnNoticesAndCountsTheUnread() throws Exception {
    String number = placed("COD");
    adminDoes(number, "confirm", null);
    MvcResult bell = ravi.get("/api/v1/notifications");
    assertThat(NotificationsTest.<Integer>at(bell, "$.unreadCount")).isEqualTo(2);
    assertThat(NotificationsTest.<List<String>>at(bell, "$.items[*].title")).containsExactly("Order confirmed", "Order received");
    assertThat(NotificationsTest.<String>at(bell, "$.items[0].link")).isEqualTo("/orders/" + number);
    String newest = at(bell, "$.items[0].id");

    ok(send(ravi, HttpMethod.POST, "/notifications/" + newest + "/read", null, null));
    assertThat(NotificationsTest.<Integer>at(ravi.get("/api/v1/notifications"), "$.unreadCount")).isEqualTo(1);
    ok(send(ravi, HttpMethod.POST, "/notifications/read-all", null, null));
    assertThat(NotificationsTest.<List<Boolean>>at(ravi.get("/api/v1/notifications"), "$.items[*].read")).containsOnly(true);

    Browser priya = new Browser(mockMvc);
    priya.login("priya");
    assertThat(NotificationsTest.<List<?>>at(priya.get("/api/v1/notifications"), "$.items")).isEmpty();
    assertThat(send(priya, HttpMethod.POST, "/notifications/" + newest + "/read", null, null).getResponse().getStatus())
        .isEqualTo(404);

    MvcResult shop = admin.get("/api/v1/admin/notifications");
    assertThat(NotificationsTest.<List<String>>at(shop, "$.items[*].link")).containsExactly("/admin/orders/" + number);
    assertThat(NotificationsTest.<Integer>at(shop, "$.unreadCount")).isEqualTo(1);
    ok(send(admin, HttpMethod.POST, "/admin/notifications/read-all", null, null));
    assertThat(NotificationsTest.<Integer>at(admin.get("/api/v1/admin/notifications"), "$.unreadCount")).isZero();
    // The admin's own bell as a customer stays apart from the shop's.
    assertThat(NotificationsTest.<List<?>>at(admin.get("/api/v1/notifications"), "$.items")).isEmpty();
  }

  // Live updates

  @Test
  void anOpenBrowserHearsWhenItsNoticesChangeAndNothingElse() throws Exception {
    MvcResult ravisStream = ravi.get("/api/v1/events");
    MvcResult adminsStream = admin.get("/api/v1/admin/events");
    assertThat(ravisStream.getRequest().isAsyncStarted()).isTrue();
    assertThat(ravisStream.getResponse().getContentType()).startsWith("text/event-stream");
    assertThat(ravisStream.getResponse().getHeader("Cache-Control")).isEqualTo("no-cache, no-transform");

    // Any copy of the application that saves a notice sends this; here it comes from another database connection.
    UUID priyasAccount = Ids.newId();
    jdbcClient.sql("select pg_notify('shop_notices', :reader)").param("reader", priyasAccount.toString())
        .query((rs, i) -> 1).list();
    placed("COD"); // a real notice for Ravi, and one for the shop
    await().atMost(Duration.ofSeconds(10)).until(() -> ravisStream.getResponse().getContentAsString().contains("event:refresh"));
    await().atMost(Duration.ofSeconds(10)).until(() -> adminsStream.getResponse().getContentAsString().contains("event:refresh"));
    assertThat(ravisStream.getResponse().getContentAsString().split("event:refresh", -1)).hasSize(2); // once: his own notice
  }

  @Test
  void aBrowserIsDisconnectedWhenTheLoginEndsAndAUserHasAtMostFiveConnections() throws Exception {
    MvcResult first = null;
    for (int i = 0; i < LiveUpdates.MAX_PER_USER; i++) {
      MvcResult stream = ravi.get("/api/v1/events");
      assertThat(stream.getRequest().isAsyncStarted()).isTrue();
      first = first == null ? stream : first;
    }
    assertThat(ravi.get("/api/v1/events").getResponse().getStatus()).isEqualTo(429);
    assertThat(liveUpdates.openConnections()).isEqualTo(LiveUpdates.MAX_PER_USER);

    ok(send(ravi, HttpMethod.POST, "/auth/logout", null, null));
    liveUpdates.heartbeat();
    assertThat(liveUpdates.openConnections()).isZero();
    // The ended stream passes the filters once more; it must finish quietly, not be refused as a visitor.
    assertThat(mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(first)).andReturn().getResponse().getStatus()).isEqualTo(200);
    assertThat(new Browser(mockMvc).get("/api/v1/events").getResponse().getStatus()).isEqualTo(401);
  }

  @Test
  void liveUpdatesDoNotKeepTheLoginAlive() throws Exception {
    String id = ravi.sessionId();
    long twentySecondsAgo = System.currentTimeMillis() - 20_000;
    jdbcClient.sql("update spring_session set last_access_time = :t where session_id = :id")
        .param("t", twentySecondsAgo).param("id", id).update();
    ravi.get("/api/v1/events");
    liveUpdates.heartbeat();
    assertThat(jdbcClient.sql("select last_access_time from spring_session where session_id = :id").param("id", id)
        .query(Long.class).single()).isEqualTo(twentySecondsAgo);
  }

  // Notify me

  @Test
  void raviIsToldWhenTheSoldOutItemIsBackAndStillThereAfterTheWait() throws Exception {
    UUID cap = variant("Cap", 20_000, 0);
    assertThat(send(ravi, HttpMethod.PUT, "/stock-alerts/" + shirt, null, null).getResponse().getStatus()).isEqualTo(409);
    assertThat(send(ravi, HttpMethod.PUT, "/stock-alerts/" + UUID.randomUUID(), null, null).getResponse().getStatus())
        .isEqualTo(404);
    ok(send(ravi, HttpMethod.PUT, "/stock-alerts/" + cap, null, null));
    ok(send(ravi, HttpMethod.PUT, "/stock-alerts/" + cap, null, null)); // twice keeps one
    assertThat(NotificationsTest.<List<String>>at(ravi.get("/api/v1/stock-alerts"), "$")).containsExactly(cap.toString());

    ok(admin.perform(admin.withCsrf(MockMvcRequestBuilders.post("/api/v1/admin/stock/" + cap + "/entries")
        .header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json")
        .content("{\"type\":\"RECEIVED\",\"quantity\":3}"))));
    TestOrders.eventsDone(jdbcClient);
    stockAlerts.checkDue();
    assertThat(notices(ravisAccount)).as("not before the wait").isEmpty();

    testClock.advance(Duration.ofMinutes(11));
    stockAlerts.checkDue();
    assertThat(notices(ravisAccount)).containsExactly(
        "BACK_IN_STOCK: Cap is available again. Stock is limited and not reserved.");
    assertThat(jdbcClient.sql("select link from notification.notification").query(String.class).single())
        .isEqualTo("/products/slug-cap");
    ravi.login("ravi"); // the wait outlasted the 10-minute test login
    assertThat(NotificationsTest.<List<?>>at(ravi.get("/api/v1/stock-alerts"), "$")).isEmpty();
    assertThat(emailsInDatabase()).containsExactly("ravi@example.com PENDING");
  }

  @Test
  void anItemThatIsGoneAgainAfterTheWaitKeepsTheAlertAndOldAlertsExpire() throws Exception {
    UUID cap = variant("Cap", 20_000, 0);
    ok(send(ravi, HttpMethod.PUT, "/stock-alerts/" + cap, null, null));
    jdbcClient.sql("update inventory.stock_level set on_hand = 1 where variant_id = :id").param("id", cap).update();
    stockAlerts.on(new com.shop.inventory.VariantBackInStock(cap));
    // The listener runs in the background, like every event listener; wait until it has set the check.
    await().atMost(Duration.ofSeconds(10)).until(() -> TenantContext.call(TenantContext.DEFAULT_TENANT, () ->
        jdbcClient.sql("select check_after is not null from notification.stock_alert where status = 'WAITING'")
            .query(Boolean.class).single()));
    jdbcClient.sql("update inventory.stock_level set on_hand = 0 where variant_id = :id").param("id", cap).update();
    testClock.advance(Duration.ofMinutes(11));
    stockAlerts.checkDue();
    assertThat(notices(ravisAccount)).isEmpty();
    assertThat(jdbcClient.sql("select status || ' ' || coalesce(check_after::text, '-') from notification.stock_alert")
        .query(String.class).single()).isEqualTo("WAITING -");

    testClock.advance(Duration.ofDays(91));
    stockAlerts.checkDue();
    assertThat(jdbcClient.sql("select status from notification.stock_alert").query(String.class).single()).isEqualTo("EXPIRED");

    ravi.login("ravi"); // 91 days later
    ok(send(ravi, HttpMethod.PUT, "/stock-alerts/" + cap, null, null));
    ok(send(ravi, HttpMethod.DELETE, "/stock-alerts/" + cap, null, null));
    assertThat(jdbcClient.sql("select status from notification.stock_alert order by created_at").query(String.class).list())
        .containsExactly("EXPIRED", "CANCELLED");
  }

  // Found in review

  @Test
  void anAlertThatHasExpiredIsNeverSentEvenWhenItsItemIsBack() throws Exception {
    UUID cap = variant("Cap", 20_000, 0);
    ok(send(ravi, HttpMethod.PUT, "/stock-alerts/" + cap, null, null));
    jdbcClient.sql("update inventory.stock_level set on_hand = 3 where variant_id = :id").param("id", cap).update();
    jdbcClient.sql("update notification.stock_alert set check_after = now() - interval '1 minute', expires_at = now() - interval '1 second'")
        .update();
    stockAlerts.checkDue();
    assertThat(notices(ravisAccount)).isEmpty();
    assertThat(jdbcClient.sql("select status from notification.stock_alert").query(String.class).single()).isEqualTo("EXPIRED");
  }

  @Test
  void aFailingMailServerEndsTheRunInsteadOfWaitingForEveryEmail() throws Exception {
    placed("COD"); // one email to Ravi and one to the shop
    recordingMailSender.failing(true);
    emails.sendDue();
    assertThat(jdbcClient.sql("select attempts from notification.message_delivery order by attempts").query(Integer.class).list())
        .containsExactly(0, 1);
  }

  @Test
  void tabsOpeningAtTheSameMomentGetNoMoreThanFiveConnectionsAndClosedOnesLeaveNothingBehind() throws Exception {
    UUID user = UUID.randomUUID();
    java.util.concurrent.atomic.AtomicInteger refused = new java.util.concurrent.atomic.AtomicInteger();
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(10)) {
      List<java.util.concurrent.Callable<Void>> tabs = new java.util.ArrayList<>();
      for (int i = 0; i < 10; i++) {
        tabs.add(() -> {
          try {
            liveUpdates.open("reader-" + user, user, "session");
          } catch (com.shop.shared.ApiException e) {
            refused.incrementAndGet();
          }
          return null;
        });
      }
      for (var f : pool.invokeAll(tabs)) {
        f.get();
      }
    }
    assertThat(liveUpdates.openConnections()).isEqualTo(LiveUpdates.MAX_PER_USER);
    assertThat(refused.get()).isEqualTo(10 - LiveUpdates.MAX_PER_USER);
    // The made-up login is not valid, so the heartbeat closes them the normal way, and nothing of the reader stays.
    liveUpdates.heartbeat();
    assertThat(liveUpdates.openConnections()).isZero();
    assertThat(liveUpdates.readers()).isEmpty();
  }
}

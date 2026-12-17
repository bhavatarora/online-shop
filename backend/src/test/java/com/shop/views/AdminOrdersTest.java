package com.shop.views;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.TestOrders;
import com.shop.shared.Ids;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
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

/** Ravi orders on the website; the admin takes the orders through every step, and back where a step was a mistake. */
@ShopTest
@AutoConfigureMockMvc
class AdminOrdersTest {

  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser ravi;
  Browser admin;
  UUID shirt;
  String address;

  @BeforeEach
  void raviHasAnAddressAndTheAdminIsLoggedIn() throws Exception {
    shirt = variant("Shirt", 84_900, 10);
    jdbcClient.sql("insert into delivery.service_area (pin_code, active) values ('560038', true)").update();
    ravi = new Browser(mockMvc);
    ravi.login("ravi");
    admin = new Browser(mockMvc);
    admin.login("admin");
    address = at(send(ravi, HttpMethod.POST, "/addresses", Map.of("recipientName", "Ravi Kumar", "phone", "9876500001",
        "line1", "12 Main Road", "city", "Bengaluru", "state", "KARNATAKA", "pinCode", "560038"), null), "$.id");
  }

  @AfterEach
  void cleanUp() {
    TestOrders.eventsDone(jdbcClient);
    jdbcClient.sql("delete from orders.order_item").update();
    jdbcClient.sql("delete from orders.order_history").update();
    TestOrders.deleteAll(jdbcClient);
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
        .param("id", id).param("name", name).param("slug", id.toString()).param("price", price).update();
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

  /** Ravi orders 2 shirts and the order number comes back. */
  private String placed(String method) throws Exception {
    send(ravi, HttpMethod.PUT, "/cart/items/" + shirt, Map.of("quantity", 2), null);
    Map<String, Object> form = new HashMap<>();
    form.put("addressId", address);
    form.put("paymentMethod", method);
    form.put("expectedTotalPaise", 0);
    long total = ((Number) at(send(ravi, HttpMethod.POST, "/checkout/quote", form, null), "$.totalPaise")).longValue();
    form.put("expectedTotalPaise", total);
    MvcResult r = send(ravi, HttpMethod.POST, "/orders", form, UUID.randomUUID());
    assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(201);
    String number = at(r, "$.orderNumber");
    if (method.equals("ONLINE")) {
      paid(number);
    }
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

  /** The admin does an action; the answer is the order afterwards. */
  private MvcResult act(String number, String action, Object body) throws Exception {
    return send(admin, HttpMethod.POST, "/admin/orders/" + number + "/" + action, body, null);
  }

  private MvcResult ok(String number, String action, Object body) throws Exception {
    MvcResult r = act(number, action, body);
    assertThat(r.getResponse().getStatus()).as(action + ": " + r.getResponse().getContentAsString()).isEqualTo(200);
    return r;
  }

  private void toShipped(String number) throws Exception {
    if (status(number).equals("AWAITING_CONFIRMATION")) {
      ok(number, "confirm", null);
    }
    ok(number, "pack", null);
    ok(number, "book", Map.of("courierName", "Delhivery", "trackingNumber", "DL123", "trackingUrl", "https://track.example/DL123"));
    ok(number, "ship", Map.of("pickedUpAt", Instant.now().minus(1, ChronoUnit.HOURS).toString()));
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
  }

  private static void assertError(MvcResult r, int status, String code) throws Exception {
    assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(status);
    assertThat(AdminOrdersTest.<String>at(r, "$.code")).isEqualTo(code);
  }

  private MvcResult order(String number) throws Exception {
    return admin.get("/api/v1/admin/orders/" + number);
  }

  private String status(String number) {
    return jdbcClient.sql("select status from orders.customer_order where order_number = :n").param("n", number)
        .query(String.class).single();
  }

  private List<String> allowed(String number) throws Exception {
    return at(order(number), "$.allowedActions");
  }

  /** On hand / reserved. */
  private String stock() {
    return jdbcClient.sql("select on_hand || '/' || reserved from inventory.stock_level where variant_id = :id")
        .param("id", shirt).query(String.class).single();
  }

  private String payment(String number) {
    return jdbcClient.sql("select status from payments.payment where order_number = :n order by id desc limit 1")
        .param("n", number).query(String.class).single();
  }

  private String parcel(String number) throws Exception {
    return at(order(number), "$.shipments[0].status");
  }

  private void assertStockAddsUp() {
    assertThat(jdbcClient.sql("""
            select count(*) from inventory.stock_level s where s.reserved <>
              (select coalesce(sum(quantity), 0) from inventory.stock_reservation r
               where r.variant_id = s.variant_id and r.status in ('HELD', 'CONFIRMED'))""").query(Long.class).single()).isZero();
    assertThat(jdbcClient.sql("""
            select count(*) from inventory.stock_level s where s.on_hand <>
              (select coalesce(sum(change), 0) from inventory.stock_movement m where m.variant_id = s.variant_id) + 10""")
        .query(Long.class).single()).isZero();
  }

  private static String today() {
    return LocalDate.now(INDIA).toString();
  }

  // From placed to delivered

  @Test
  void aCashOrderGoesFromConfirmedToDeliveredAndTheCashIsCollected() throws Exception {
    String number = placed("COD");
    assertThat(allowed(number)).containsExactly("confirm", "cancel");
    assertThat(stock()).isEqualTo("10/2");

    MvcResult confirmed = ok(number, "confirm", null);
    assertThat(AdminOrdersTest.<String>at(confirmed, "$.status")).isEqualTo("CONFIRMED");
    assertThat(AdminOrdersTest.<Object>at(confirmed, "$.expiresAt")).isNull();
    assertThat(AdminOrdersTest.<List<String>>at(confirmed, "$.allowedActions")).containsExactly("pack", "cancel");

    ok(number, "pack", null);
    assertThat(stock()).isEqualTo("8/0");
    assertThat(allowed(number)).containsExactly("book", "cancel");
    assertError(act(number, "ship", Map.of("pickedUpAt", Instant.now().toString())), 409, "STATUS_CHANGED");

    assertError(act(number, "book", Map.of("courierName", "Delhivery", "trackingNumber", "DL1", "trackingUrl", "http://x")),
        422, "VALIDATION_FAILED");
    ok(number, "book", Map.of("courierName", "Delhivery", "trackingNumber", "DL1"));
    MvcResult rebooked = ok(number, "book", Map.of("courierName", "Blue Dart", "trackingNumber", "BD9"));
    assertThat(AdminOrdersTest.<List<String>>at(rebooked, "$.shipments[*].courierName")).containsExactly("Blue Dart");
    assertThat(AdminOrdersTest.<List<String>>at(rebooked, "$.allowedActions")).containsExactly("book", "ship", "cancel");

    assertError(act(number, "ship", Map.of("pickedUpAt", Instant.now().plus(1, ChronoUnit.DAYS).toString())), 422,
        "VALIDATION_FAILED");
    ok(number, "ship", Map.of("pickedUpAt", Instant.now().toString()));
    assertThat(parcel(number)).isEqualTo("PICKED_UP");
    assertThat(allowed(number)).containsExactly("attemptFailed", "deliver", "notDelivered", "correct");

    ok(number, "attempt-failed", Map.of("note", "Nobody at home"));
    assertThat(status(number)).isEqualTo("SHIPPED");
    assertThat(parcel(number)).isEqualTo("ATTEMPT_FAILED");

    assertError(act(number, "deliver", Map.of("deliveredOn", LocalDate.now(INDIA).plusDays(1).toString())), 422,
        "VALIDATION_FAILED");
    MvcResult delivered = ok(number, "deliver", Map.of("deliveredOn", today()));
    assertThat(AdminOrdersTest.<String>at(delivered, "$.status")).isEqualTo("DELIVERED");
    assertThat(AdminOrdersTest.<String>at(delivered, "$.deliveredOn")).isEqualTo(today());
    assertThat(AdminOrdersTest.<String>at(delivered, "$.payments[0].status")).isEqualTo("COLLECTED");
    assertThat(AdminOrdersTest.<String>at(delivered, "$.shipments[0].status")).isEqualTo("DELIVERED");
    assertThat(AdminOrdersTest.<List<String>>at(delivered, "$.history[*].newStatus")).containsExactly(
        "AWAITING_CONFIRMATION", "CONFIRMED", "PACKED", "PACKED", "PACKED", "SHIPPED", "SHIPPED", "DELIVERED");
    assertThat(AdminOrdersTest.<List<String>>at(delivered, "$.history[1:].actorName")).containsOnly("Admin");
    assertThat(AdminOrdersTest.<List<String>>at(delivered, "$.history[*].note")).contains(
        "Parcel booked with Blue Dart, tracking number BD9", "Delivery attempt failed: Nobody at home");

    // Ravi sees the same order, with the courier link.
    assertThat(AdminOrdersTest.<String>at(ravi.get("/api/v1/orders/" + number), "$.status")).isEqualTo("DELIVERED");
    assertStockAddsUp();
  }

  @Test
  void aStepThatDoesNotFitTheStatusIsRefused() throws Exception {
    String number = placed("COD");
    assertError(act(number, "pack", null), 409, "STATUS_CHANGED");
    assertError(act(number, "deliver", Map.of("deliveredOn", today())), 409, "STATUS_CHANGED");
    ok(number, "confirm", null);
    assertError(act(number, "confirm", null), 409, "STATUS_CHANGED");
    assertError(act(number, "correct", Map.of("toStatus", "CONFIRMED", "reason", "x")), 409, "STATUS_CHANGED");
    assertError(act("000000-0000", "confirm", null), 404, "NOT_FOUND");
    assertError(admin.get("/api/v1/admin/orders/000000-0000"), 404, "NOT_FOUND");
  }

  // Cancelling

  @Test
  void theAdminCancelsWithANoteAndTheItemsComeBack() throws Exception {
    String cash = placed("COD");
    assertError(act(cash, "cancel", Map.of("note", " ")), 422, "VALIDATION_FAILED");
    MvcResult cancelled = ok(cash, "cancel", Map.of("note", "Customer called to cancel"));
    assertThat(AdminOrdersTest.<String>at(cancelled, "$.status")).isEqualTo("CANCELLED");
    assertThat(AdminOrdersTest.<String>at(cancelled, "$.cancelReason")).isEqualTo("BY_ADMIN");
    assertThat(AdminOrdersTest.<String>at(cancelled, "$.history[1].note")).isEqualTo("Customer called to cancel");
    assertThat(AdminOrdersTest.<List<String>>at(cancelled, "$.allowedActions")).isEmpty();
    assertThat(payment(cash)).isEqualTo("NOT_COLLECTED");
    assertThat(stock()).isEqualTo("10/0");
    assertStockAddsUp();
  }

  @Test
  void aPackedAndPaidOrderIsCancelledWithItsItemsBackOnTheShelfItsParcelCancelledAndARefund() throws Exception {
    String number = placed("ONLINE");
    assertThat(status(number)).isEqualTo("CONFIRMED");
    ok(number, "pack", null);
    ok(number, "book", Map.of("courierName", "Delhivery", "trackingNumber", "DL1"));
    assertThat(stock()).isEqualTo("8/0");

    MvcResult cancelled = ok(number, "cancel", Map.of("note", "Out of delivery area after all"));
    assertThat(stock()).isEqualTo("10/0");
    assertThat(AdminOrdersTest.<String>at(cancelled, "$.shipments[0].status")).isEqualTo("CANCELLED");
    assertThat(AdminOrdersTest.<List<String>>at(cancelled, "$.refunds[*].reason")).containsExactly("CANCELLED");
    assertThat(AdminOrdersTest.<List<Integer>>at(cancelled, "$.refunds[*].amountPaise")).containsExactly(169_800);
    assertStockAddsUp();
  }

  /** The customer may cancel only until the order is packed, so exactly one of the two succeeds. */
  @Test
  void theCustomerCancellingWhileTheAdminPacksOneWins() throws Exception {
    for (int i = 0; i < 6; i++) {
      String number = placed("COD");
      ok(number, "confirm", null);
      int pack;
      int cancel;
      try (var pool = Executors.newFixedThreadPool(2)) {
        var results = pool.invokeAll(List.<Callable<Integer>>of(
            () -> act(number, "pack", null).getResponse().getStatus(),
            () -> send(ravi, HttpMethod.POST, "/orders/" + number + "/cancel", null, null).getResponse().getStatus()));
        pack = results.get(0).get();
        cancel = results.get(1).get();
      }
      assertThat(List.of(pack, cancel)).containsExactlyInAnyOrder(200, 409);
      assertThat(status(number)).isEqualTo(pack == 200 ? "PACKED" : "CANCELLED");
      assertThat(stock()).isEqualTo(pack == 200 ? "8/0" : "10/0");
      if (pack == 200) {
        ok(number, "cancel", Map.of("note", "Tidy up"));
      }
      assertThat(stock()).isEqualTo("10/0");
      assertStockAddsUp();
    }
  }

  /** The admin may cancel a packed order, so whichever comes first, the order ends cancelled with its items back. */
  @Test
  void theAdminCancellingWhilePackingEndsCancelledWithTheItemsBack() throws Exception {
    for (int i = 0; i < 6; i++) {
      String number = placed("COD");
      ok(number, "confirm", null);
      try (var pool = Executors.newFixedThreadPool(2)) {
        for (var f : pool.invokeAll(List.<Callable<Integer>>of(
            () -> act(number, "pack", null).getResponse().getStatus(),
            () -> act(number, "cancel", Map.of("note", "Changed mind")).getResponse().getStatus()))) {
          assertThat(f.get()).isIn(200, 409);
        }
      }
      assertThat(status(number)).isEqualTo("CANCELLED");
      assertThat(stock()).isEqualTo("10/0");
      assertStockAddsUp();
    }
  }

  // Not delivered

  @Test
  void aReturnedParcelIsRestockedOnceAndThenOnlyAReplacementCanBeSent() throws Exception {
    String number = placed("COD");
    toShipped(number);
    assertError(act(number, "not-delivered", Map.of("outcome", "DELIVERED", "note", "x")), 422, "VALIDATION_FAILED");
    MvcResult back = ok(number, "not-delivered", Map.of("outcome", "RETURNED", "note", "Refused at the door"));
    assertThat(AdminOrdersTest.<String>at(back, "$.status")).isEqualTo("NOT_DELIVERED");
    assertThat(AdminOrdersTest.<String>at(back, "$.notDeliveredAt")).isNotNull();
    assertThat(AdminOrdersTest.<String>at(back, "$.shipments[0].status")).isEqualTo("RETURNED");
    assertThat(payment(number)).isEqualTo("NOT_COLLECTED");
    assertThat(AdminOrdersTest.<List<String>>at(back, "$.allowedActions"))
        .containsExactly("restock", "resend", "resendReplacement", "correct");
    assertThat(AdminOrdersTest.<List<String>>at(back, "$.attention")).containsExactly("NOT_DELIVERED");

    assertError(act(number, "restock", List.of(Map.of("variantId", shirt, "quantity", 3))), 422, "VALIDATION_FAILED");
    assertError(act(number, "restock", List.of(Map.of("variantId", UUID.randomUUID(), "quantity", 1))), 422,
        "VALIDATION_FAILED");
    MvcResult restocked = ok(number, "restock", List.of(Map.of("variantId", shirt, "quantity", 1)));
    assertThat(stock()).isEqualTo("9/0");
    assertThat(AdminOrdersTest.<Boolean>at(restocked, "$.restocked")).isTrue();
    assertThat(AdminOrdersTest.<List<String>>at(restocked, "$.attention")).isEmpty();
    assertThat(AdminOrdersTest.<List<String>>at(restocked, "$.allowedActions")).containsExactly("resendReplacement");
    assertError(act(number, "restock", List.of()), 409, "STATUS_CHANGED");
    assertError(act(number, "resend", Map.of("replacement", false)), 409, "STATUS_CHANGED");
    assertError(act(number, "correct", Map.of("toStatus", "SHIPPED", "reason", "x")), 409, "STATUS_CHANGED");

    MvcResult resent = ok(number, "resend", Map.of("replacement", true));
    assertThat(AdminOrdersTest.<String>at(resent, "$.status")).isEqualTo("PACKED");
    assertThat(AdminOrdersTest.<Boolean>at(resent, "$.restocked")).isFalse();
    assertThat(stock()).isEqualTo("7/0");
    assertThat(payment(number)).isEqualTo("PENDING");
    assertThat(AdminOrdersTest.<List<String>>at(resent, "$.allowedActions")).containsExactly("book", "cancel");

    // The replacement is booked, sent and delivered as a new parcel.
    ok(number, "book", Map.of("courierName", "Blue Dart", "trackingNumber", "BD2"));
    ok(number, "ship", Map.of("pickedUpAt", Instant.now().toString()));
    MvcResult delivered = ok(number, "deliver", Map.of("deliveredOn", today()));
    assertThat(AdminOrdersTest.<List<String>>at(delivered, "$.shipments[*].status")).containsExactly("DELIVERED", "RETURNED");
    assertThat(payment(number)).isEqualTo("COLLECTED");
    assertStockAddsUp();
  }

  @Test
  void theSameReturnedParcelIsSentAgainWithoutTouchingTheStock() throws Exception {
    String number = placed("COD");
    toShipped(number);
    ok(number, "not-delivered", Map.of("outcome", "RETURNED", "note", "Wrong address"));
    MvcResult resent = ok(number, "resend", Map.of("replacement", false));
    assertThat(AdminOrdersTest.<String>at(resent, "$.status")).isEqualTo("PACKED");
    assertThat(stock()).isEqualTo("8/0");
    assertThat(payment(number)).isEqualTo("PENDING");
    assertStockAddsUp();
  }

  @Test
  void nothingFromAReturnedParcelMayBeGoodAndALostParcelCanOnlyBeReplaced() throws Exception {
    String returned = placed("COD");
    toShipped(returned);
    ok(returned, "not-delivered", Map.of("outcome", "RETURNED", "note", "Damaged in transit"));
    ok(returned, "restock", List.of());
    assertThat(stock()).isEqualTo("8/0");

    String lost = placed("COD");
    toShipped(lost);
    ok(lost, "not-delivered", Map.of("outcome", "LOST", "note", "Courier lost it"));
    assertThat(allowed(lost)).containsExactly("resendReplacement", "correct");
    assertError(act(lost, "restock", List.of()), 409, "STATUS_CHANGED");
    assertError(act(lost, "resend", Map.of("replacement", false)), 409, "STATUS_CHANGED");
    ok(lost, "resend", Map.of("replacement", true));
    assertThat(stock()).isEqualTo("4/0");
    assertStockAddsUp();
  }

  @Test
  void aPaidOrderThatWasNotDeliveredNeedsAttentionAndIsHighlightedAfterAWeek() throws Exception {
    String number = placed("ONLINE");
    toShipped(number);
    ok(number, "not-delivered", Map.of("outcome", "LOST", "note", "Lost"));
    assertThat(AdminOrdersTest.<List<String>>at(order(number), "$.attention")).containsExactly("NOT_DELIVERED");
    assertThat(AdminOrdersTest.<Boolean>at(order(number), "$.highlighted")).isFalse();
    jdbcClient.sql("update orders.customer_order set not_delivered_at = now() - interval '8 days' where order_number = :n")
        .param("n", number).update();
    assertThat(AdminOrdersTest.<Boolean>at(order(number), "$.highlighted")).isTrue();
    MvcResult list = admin.get("/api/v1/admin/orders?attention=NOT_DELIVERED");
    assertThat(AdminOrdersTest.<List<String>>at(list, "$.items[*].orderNumber")).containsExactly(number);
    assertThat(AdminOrdersTest.<List<Boolean>>at(list, "$.items[*].highlighted")).containsExactly(true);
  }

  // Corrections

  @Test
  void stepsEnteredByMistakeAreTakenBackWithAReason() throws Exception {
    String number = placed("COD");
    toShipped(number);
    assertError(act(number, "correct", Map.of("toStatus", "PACKED", "reason", "")), 422, "VALIDATION_FAILED");
    MvcResult unshipped = ok(number, "correct", Map.of("toStatus", "PACKED", "reason", "Courier did not come"));
    assertThat(AdminOrdersTest.<String>at(unshipped, "$.status")).isEqualTo("PACKED");
    assertThat(AdminOrdersTest.<String>at(unshipped, "$.shipments[0].status")).isEqualTo("BOOKED");

    ok(number, "ship", Map.of("pickedUpAt", Instant.now().minus(3, ChronoUnit.DAYS).toString()));
    ok(number, "deliver", Map.of("deliveredOn", today()));
    MvcResult redated = ok(number, "correct", Map.of("toStatus", "DELIVERED", "deliveredOn",
        LocalDate.now(INDIA).minusDays(1).toString(), "reason", "Delivered yesterday"));
    assertThat(AdminOrdersTest.<String>at(redated, "$.deliveredOn")).isEqualTo(LocalDate.now(INDIA).minusDays(1).toString());
    assertThat(AdminOrdersTest.<String>at(redated, "$.shipments[0].deliveredOn"))
        .isEqualTo(LocalDate.now(INDIA).minusDays(1).toString());

    MvcResult undelivered = ok(number, "correct", Map.of("toStatus", "SHIPPED", "reason", "Wrong order marked"));
    assertThat(AdminOrdersTest.<String>at(undelivered, "$.status")).isEqualTo("SHIPPED");
    assertThat(AdminOrdersTest.<Object>at(undelivered, "$.deliveredOn")).isNull();
    assertThat(AdminOrdersTest.<String>at(undelivered, "$.shipments[0].status")).isEqualTo("PICKED_UP");
    assertThat(payment(number)).isEqualTo("PENDING");

    ok(number, "not-delivered", Map.of("outcome", "RETURNED", "note", "Refused"));
    MvcResult back = ok(number, "correct", Map.of("toStatus", "SHIPPED", "reason", "It is still on its way"));
    assertThat(AdminOrdersTest.<String>at(back, "$.status")).isEqualTo("SHIPPED");
    assertThat(AdminOrdersTest.<Object>at(back, "$.notDeliveredAt")).isNull();
    assertThat(payment(number)).isEqualTo("PENDING");
    assertError(act(number, "correct", Map.of("toStatus", "CONFIRMED", "reason", "x")), 422, "VALIDATION_FAILED");
    assertStockAddsUp();
  }

  @Test
  void aDeliveryCannotBeTakenBackOnceTheCourierHasPaidTheCash() throws Exception {
    String number = placed("COD");
    toShipped(number);
    ok(number, "deliver", Map.of("deliveredOn", today()));
    jdbcClient.sql("update payments.payment set status = 'RECEIVED' where order_number = :n").param("n", number).update();
    // A return can still be recorded, but the delivery can no longer be taken back.
    assertThat(allowed(number)).containsExactly("returnItems");
    assertError(act(number, "correct", Map.of("toStatus", "SHIPPED", "reason", "x")), 409, "STATUS_CHANGED");
  }

  // Notes, list and attention

  @Test
  void notesAreKeptInTheHistoryInEveryStatus() throws Exception {
    String number = placed("COD");
    assertError(act(number, "notes", Map.of("note", "")), 422, "VALIDATION_FAILED");
    MvcResult noted = ok(number, "notes", Map.of("note", "Customer asked for a call before delivery"));
    assertThat(AdminOrdersTest.<String>at(noted, "$.history[1].oldStatus")).isEqualTo("AWAITING_CONFIRMATION");
    assertThat(AdminOrdersTest.<String>at(noted, "$.history[1].newStatus")).isEqualTo("AWAITING_CONFIRMATION");
    assertThat(AdminOrdersTest.<String>at(noted, "$.history[1].actorType")).isEqualTo("ADMIN");
    ok(number, "cancel", Map.of("note", "Stop"));
    ok(number, "notes", Map.of("note", "Refund not needed, it was cash"));
  }

  @Test
  void theListIsSearchedAndFilteredAndCountsWhatNeedsAttention() throws Exception {
    String cash = placed("COD");
    String online = placed("ONLINE");
    String packed = placed("COD");
    ok(packed, "confirm", null);
    ok(packed, "pack", null);

    MvcResult all = admin.get("/api/v1/admin/orders");
    assertThat(AdminOrdersTest.<List<String>>at(all, "$.items[*].orderNumber")).containsExactly(packed, online, cash);
    assertThat(AdminOrdersTest.<Integer>at(all, "$.totalItems")).isEqualTo(3);
    assertThat(AdminOrdersTest.<String>at(all, "$.items[2].customerName")).isEqualTo("Ravi Kumar");
    assertThat(AdminOrdersTest.<String>at(all, "$.items[2].city")).isEqualTo("Bengaluru");
    assertThat(AdminOrdersTest.<Integer>at(all, "$.items[2].itemCount")).isEqualTo(2);
    assertThat(AdminOrdersTest.<List<String>>at(all, "$.items[2].attention")).containsExactly("CONFIRM_COD");

    MvcResult counts = admin.get("/api/v1/admin/orders/attention");
    assertThat(AdminOrdersTest.<Integer>at(counts, "$.CONFIRM_COD")).isEqualTo(1);
    assertThat(AdminOrdersTest.<Integer>at(counts, "$.TO_PACK")).isEqualTo(1);
    assertThat(AdminOrdersTest.<Integer>at(counts, "$.TO_SHIP")).isEqualTo(1);
    assertThat(AdminOrdersTest.<Integer>at(counts, "$.NOT_DELIVERED")).isZero();
    assertThat(AdminOrdersTest.<Integer>at(counts, "$.MESSAGE_FAILED")).isZero();

    assertThat(numbers("?attention=TO_PACK")).containsExactly(online);
    assertThat(numbers("?status=PACKED")).containsExactly(packed);
    assertThat(numbers("?paymentMethod=ONLINE")).containsExactly(online);
    assertThat(numbers("?source=WHATSAPP")).isEmpty();
    assertThat(numbers("?q=" + cash)).containsExactly(cash);
    assertThat(numbers("?q=ravi")).hasSize(3);
    // The test browser encodes the address, so the search text is written as typed.
    assertThat(numbers("?q=+91 98765 00001")).hasSize(3);
    assertThat(numbers("?q=%")).isEmpty();
    assertThat(numbers("?q=_")).isEmpty();
    String accountId = at(order(cash), "$.customer.accountId");
    assertThat(numbers("?accountId=" + accountId)).hasSize(3);
    assertThat(numbers("?accountId=" + UUID.randomUUID())).isEmpty();
  }

  private List<String> numbers(String query) throws Exception {
    return at(admin.get("/api/v1/admin/orders" + query), "$.items[*].orderNumber");
  }

  @Test
  void theDetailsShowCustomerItemsPaymentsAndWhatCanBeDoneNext() throws Exception {
    String number = placed("ONLINE");
    MvcResult r = order(number);
    assertThat(AdminOrdersTest.<String>at(r, "$.customer.email")).isEqualTo("ravi@example.com");
    assertThat(AdminOrdersTest.<String>at(r, "$.address.pinCode")).isEqualTo("560038");
    assertThat(AdminOrdersTest.<List<String>>at(r, "$.items[*].sku")).containsExactly("SKU-Shirt");
    assertThat(AdminOrdersTest.<List<Boolean>>at(r, "$.payments[*].counts")).containsExactly(true);
    assertThat(AdminOrdersTest.<List<String>>at(r, "$.payments[*].status")).containsExactly("PAID");
    assertThat(AdminOrdersTest.<List<String>>at(r, "$.allowedActions")).containsExactly("pack", "cancel");
    assertThat(AdminOrdersTest.<String>at(r, "$.history[1].actorName")).isEqualTo("System");
    // Customers do not reach the admin's view of their own order.
    assertThat(ravi.get("/api/v1/admin/orders/" + number).getResponse().getStatus()).isEqualTo(403);
  }
}

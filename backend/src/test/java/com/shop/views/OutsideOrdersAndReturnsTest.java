package com.shop.views;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.TestClock;
import com.shop.TestOrders;
import com.shop.settings.SettingsApi;
import com.shop.shared.Ids;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.json.JsonMapper;

/** The admin enters WhatsApp and phone orders, records returns, refunds, and enters the money the courier paid. */
@ShopTest
@AutoConfigureMockMvc
class OutsideOrdersAndReturnsTest {

  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired SettingsApi settingsApi;
  @Autowired TestClock testClock;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser admin;
  Browser ravi;
  UUID shirt;
  UUID cap;

  @BeforeEach
  void stockPinCodesAndLogins() throws Exception {
    shirt = variant("Shirt", 84_900, 10);
    cap = variant("Cap", 20_000, 5);
    jdbcClient.sql("insert into delivery.service_area (pin_code, active) values ('560038', true)").update();
    admin = new Browser(mockMvc);
    admin.login("admin");
    ravi = new Browser(mockMvc);
    ravi.login("ravi");
  }

  @AfterEach
  void cleanUp() {
    testClock.reset();
    TestOrders.eventsDone(jdbcClient);
    settingsApi.update(Map.of("payments.cod-enabled", "true", "payments.cod-max-paise", "500000"), null);
    for (String table : List.of("orders.return_history", "orders.return_item", "orders.return_case", "orders.order_item",
        "orders.order_history")) {
      jdbcClient.sql("delete from " + table).update();
    }
    TestOrders.deleteAll(jdbcClient);
    jdbcClient.sql("delete from customer.account where source = 'ADMIN'").update();
    for (String table : List.of("payments.simulator_payment", "settings.setting_change", "delivery.service_area",
        "customer.address", "cart.cart_item", "inventory.stock_movement", "inventory.stock_reservation",
        "inventory.stock_level", "catalogue.product_variant", "catalogue.product", "event_publication")) {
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

  private MvcResult post(String path, Object body) throws Exception {
    return send(admin, HttpMethod.POST, path, body, null);
  }

  private MvcResult ok(MvcResult r) throws Exception {
    assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isIn(200, 201);
    return r;
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
  }

  private static void assertError(MvcResult r, int status, String code) throws Exception {
    assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(status);
    assertThat(OutsideOrdersAndReturnsTest.<String>at(r, "$.code")).isEqualTo(code);
  }

  private static Map<String, Object> address(String pin) {
    return Map.of("recipientName", "Meena Iyer", "phone", "98450 12345", "line1", "4 Lake View", "city", "Bengaluru",
        "state", "KARNATAKA", "pinCode", pin);
  }

  private static Map<String, Object> line(UUID variant, int quantity) {
    return Map.of("variantId", variant, "quantity", quantity);
  }

  /** A WhatsApp order for a new customer; the caller changes what the test is about. */
  private Map<String, Object> form() {
    Map<String, Object> form = new HashMap<>();
    form.put("newCustomer", Map.of("name", "Meena Iyer", "phone", "9845012345"));
    form.put("source", "WHATSAPP");
    form.put("items", List.of(line(shirt, 2)));
    form.put("address", address("560038"));
    form.put("paymentMethod", "COD");
    form.put("overrideLimits", false);
    return form;
  }

  /** The total from the quote, so the order is placed with what the admin saw. */
  private long quoted(Map<String, Object> form) throws Exception {
    Map<String, Object> q = new HashMap<>();
    q.put("items", form.get("items"));
    q.put("pinCode", ((Map<?, ?>) form.get("address")).get("pinCode"));
    q.put("paymentMethod", form.get("paymentMethod"));
    q.put("discountPaise", form.get("discountPaise"));
    return ((Number) at(ok(post("/admin/orders/quote", q)), "$.totalPaise")).longValue();
  }

  private MvcResult place(Map<String, Object> form, UUID key) throws Exception {
    if (!form.containsKey("expectedTotalPaise")) {
      form.put("expectedTotalPaise", quoted(form));
    }
    return send(admin, HttpMethod.POST, "/admin/orders", form, key);
  }

  private String placed(Map<String, Object> form) throws Exception {
    return at(ok(place(form, UUID.randomUUID())), "$.orderNumber");
  }

  /** On hand / reserved. */
  private String stock(UUID variant) {
    return jdbcClient.sql("select on_hand || '/' || reserved from inventory.stock_level where variant_id = :id")
        .param("id", variant).query(String.class).single();
  }

  private MvcResult order(String number) throws Exception {
    return admin.get("/api/v1/admin/orders/" + number);
  }

  /** Confirmed to delivered today. */
  private void delivered(String number) throws Exception {
    ok(post("/admin/orders/" + number + "/pack", null));
    ok(post("/admin/orders/" + number + "/book", Map.of("courierName", "Delhivery", "trackingNumber", "DL1")));
    ok(post("/admin/orders/" + number + "/ship", Map.of("pickedUpAt", Instant.now().minusSeconds(3600).toString())));
    ok(post("/admin/orders/" + number + "/deliver", Map.of("deliveredOn", today().toString())));
  }

  private static LocalDate today() {
    return LocalDate.now(INDIA);
  }

  /** Ravi buys on the website and pays online; the order number. */
  private String raviPaidOnline(int shirts) throws Exception {
    send(ravi, HttpMethod.PUT, "/cart/items/" + shirt, Map.of("quantity", shirts), null);
    String addressId = at(send(ravi, HttpMethod.POST, "/addresses", address("560038"), null), "$.id");
    Map<String, Object> form = new HashMap<>(Map.of("addressId", addressId, "paymentMethod", "ONLINE", "expectedTotalPaise", 0));
    form.put("expectedTotalPaise", at(send(ravi, HttpMethod.POST, "/checkout/quote", form, null), "$.totalPaise"));
    String number = at(send(ravi, HttpMethod.POST, "/orders", form, UUID.randomUUID()), "$.orderNumber");
    String attempt = jdbcClient.sql("select provider_order_ref from payments.payment where order_number = :n")
        .param("n", number).query(String.class).single();
    long amount = jdbcClient.sql("select amount_paise from payments.payment where order_number = :n")
        .param("n", number).query(Long.class).single();
    byte[] body = jsonMapper.writeValueAsBytes(Map.of("eventId", UUID.randomUUID().toString(), "type", "PAYMENT_SUCCEEDED",
        "paymentRef", attempt, "amountPaise", amount));
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/payments/webhook/simulator").contentType("application/json")
        .header("X-Signature", HexFormat.of().formatHex(mac.doFinal(body))).content(body));
    TestOrders.eventsDone(jdbcClient);
    return number;
  }

  /** The admin's login is older than 5 minutes while the session goes on. */
  private void loginGetsOld() throws Exception {
    for (int i = 0; i < 4; i++) {
      testClock.advance(Duration.ofSeconds(90));
      admin.get("/api/v1/admin/orders/attention");
    }
  }

  // Orders entered by an admin

  @Test
  void aWhatsAppOrderForANewCustomerWithADiscountStartsConfirmed() throws Exception {
    Map<String, Object> form = form();
    form.put("discountPaise", 10_000L);
    form.put("discountReason", "Regular customer");
    MvcResult quote = ok(post("/admin/orders/quote", Map.of("items", List.of(line(shirt, 2)), "pinCode", "560038",
        "paymentMethod", "COD", "discountPaise", 10_000)));
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(quote, "$.itemsTotalPaise")).isEqualTo(169_800);
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(quote, "$.totalPaise")).isEqualTo(159_800);
    assertThat(OutsideOrdersAndReturnsTest.<List<?>>at(quote, "$.warnings")).isEmpty();

    UUID key = UUID.randomUUID();
    MvcResult placed = ok(place(form, key));
    assertThat(placed.getResponse().getStatus()).isEqualTo(201);
    String number = at(placed, "$.orderNumber");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(placed, "$.status")).isEqualTo("CONFIRMED");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(placed, "$.source")).isEqualTo("WHATSAPP");
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(placed, "$.discountPaise")).isEqualTo(10_000);
    assertThat(OutsideOrdersAndReturnsTest.<String>at(placed, "$.discountReason")).isEqualTo("Regular customer");
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(placed, "$.totalPaise")).isEqualTo(159_800);
    assertThat(OutsideOrdersAndReturnsTest.<String>at(placed, "$.customer.name")).isEqualTo("Meena Iyer");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(placed, "$.customer.phone")).isEqualTo("+919845012345");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(placed, "$.address.phone")).isEqualTo("+919845012345");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(placed, "$.payments[*].status")).containsExactly("PENDING");
    assertThat(OutsideOrdersAndReturnsTest.<List<Boolean>>at(placed, "$.payments[*].counts")).containsExactly(true);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(placed, "$.allowedActions")).containsExactly("pack", "cancel");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(placed, "$.history[0].actorName")).isEqualTo("Admin");
    assertThat(stock(shirt)).isEqualTo("10/2");
    assertThat(jdbcClient.sql("select status from inventory.stock_reservation where reference_id = (select id from "
        + "orders.customer_order where order_number = :n)").param("n", number).query(String.class).single())
        .isEqualTo("CONFIRMED");
    assertThat(jdbcClient.sql("select source || ' ' || coalesce(created_by::text, '-') from customer.account where name = 'Meena Iyer'")
        .query(String.class).single()).startsWith("ADMIN ").doesNotEndWith("-");

    // A double click gives one order; the same key with another total is refused.
    assertThat(OutsideOrdersAndReturnsTest.<String>at(ok(place(form, key)), "$.orderNumber")).isEqualTo(number);
    form.put("expectedTotalPaise", 1L);
    assertError(send(admin, HttpMethod.POST, "/admin/orders", form, key), 409, "KEY_REUSED");
    assertThat(jdbcClient.sql("select count(*) from orders.customer_order").query(Long.class).single()).isEqualTo(1);
    assertThat(jdbcClient.sql("select count(*) from customer.account where name = 'Meena Iyer'").query(Long.class).single())
        .isEqualTo(1);
  }

  @Test
  void aPhoneOrderForAnExistingCustomerPaidDirectlyIsPaidAndHisOwn() throws Exception {
    String raviAccount = jdbcClient.sql("select a.id from customer.account a where a.contact_email = 'ravi@example.com'")
        .query(String.class).single();
    Map<String, Object> form = form();
    form.remove("newCustomer");
    form.put("accountId", raviAccount);
    form.put("source", "PHONE");
    form.put("paymentMethod", "DIRECT");
    form.put("paymentReference", "UPI 4411");
    String number = placed(form);
    MvcResult o = order(number);
    assertThat(OutsideOrdersAndReturnsTest.<String>at(o, "$.payments[0].status")).isEqualTo("PAID");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(o, "$.payments[0].reference")).isEqualTo("UPI 4411");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(ravi.get("/api/v1/orders/" + number), "$.status")).isEqualTo("CONFIRMED");
  }

  @Test
  void mistakesInTheFormAreRefused() throws Exception {
    Map<String, Object> both = form();
    both.put("accountId", UUID.randomUUID().toString());
    both.put("expectedTotalPaise", 0L);
    assertError(send(admin, HttpMethod.POST, "/admin/orders", both, UUID.randomUUID()), 422, "VALIDATION_FAILED");

    Map<String, Object> website = form();
    website.put("source", "WEBSITE");
    website.put("paymentMethod", "DIRECT");
    website.put("discountPaise", 500L);
    website.put("expectedTotalPaise", 0L);
    MvcResult r = send(admin, HttpMethod.POST, "/admin/orders", website, UUID.randomUUID());
    assertError(r, 422, "VALIDATION_FAILED");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(r, "$.fieldErrors[*].field"))
        .containsExactlyInAnyOrder("source", "paymentReference", "discountReason");

    Map<String, Object> badPhone = form();
    badPhone.put("newCustomer", Map.of("name", "Meena", "phone", "12345"));
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(place(badPhone, UUID.randomUUID()), "$.fieldErrors[*].field"))
        .containsExactly("newCustomer.phone");
    Map<String, Object> badAddress = form();
    badAddress.put("address", address("012345"));
    badAddress.put("expectedTotalPaise", 0L);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(place(badAddress, UUID.randomUUID()), "$.fieldErrors[*].field"))
        .containsExactly("address.pinCode");

    Map<String, Object> tooMuchDiscount = form();
    tooMuchDiscount.put("discountPaise", 169_801L);
    tooMuchDiscount.put("discountReason", "x");
    tooMuchDiscount.put("expectedTotalPaise", 0L);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(place(tooMuchDiscount, UUID.randomUUID()), "$.fieldErrors[*].field"))
        .containsExactly("discountPaise");

    Map<String, Object> tooMany = form();
    tooMany.put("items", List.of(line(shirt, 1001)));
    tooMany.put("expectedTotalPaise", 0L);
    assertError(place(tooMany, UUID.randomUUID()), 422, "VALIDATION_FAILED");

    Map<String, Object> oldTotal = form();
    oldTotal.put("expectedTotalPaise", 100L);
    MvcResult changed = place(oldTotal, UUID.randomUUID());
    assertError(changed, 409, "TOTAL_CHANGED");
    assertThat(((Number) at(changed, "$.details.totalPaise")).longValue()).isEqualTo(quoted(form()));

    assertThat(jdbcClient.sql("select count(*) from orders.customer_order").query(Long.class).single()).isZero();
    assertThat(jdbcClient.sql("select count(*) from customer.account where source = 'ADMIN'").query(Long.class).single()).isZero();
    assertThat(stock(shirt)).isEqualTo("10/0");
  }

  @Test
  void limitsCanBeOverriddenButStockNever() throws Exception {
    Map<String, Object> unserved = form();
    unserved.put("address", address("110001"));
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(ok(post("/admin/orders/quote",
        Map.of("items", List.of(line(shirt, 2)), "pinCode", "110001", "paymentMethod", "COD"))), "$.warnings"))
        .containsExactly("AREA_NOT_SERVED");
    assertError(place(unserved, UUID.randomUUID()), 409, "AREA_NOT_SERVED");
    unserved.put("overrideLimits", true);
    String number = placed(unserved);
    assertThat(OutsideOrdersAndReturnsTest.<String>at(order(number), "$.history[0].note")).contains("AREA_NOT_SERVED");

    settingsApi.update(Map.of("payments.cod-max-paise", "100000"), null);
    Map<String, Object> aboveLimit = form();
    aboveLimit.put("items", List.of(line(cap, 1), line(shirt, 2)));
    assertError(place(aboveLimit, UUID.randomUUID()), 409, "PAYMENT_METHOD_NOT_ALLOWED");
    aboveLimit.put("overrideLimits", true);
    placed(aboveLimit);

    settingsApi.update(Map.of("payments.cod-enabled", "false"), null);
    Map<String, Object> codOff = form();
    codOff.put("items", List.of(line(cap, 1)));
    codOff.put("overrideLimits", true);
    assertError(place(codOff, UUID.randomUUID()), 409, "PAYMENT_METHOD_NOT_ALLOWED");

    Map<String, Object> tooFew = form();
    tooFew.put("items", List.of(line(shirt, 7)));
    tooFew.put("paymentMethod", "DIRECT");
    tooFew.put("paymentReference", "Bank 1");
    tooFew.put("overrideLimits", true);
    MvcResult q = ok(post("/admin/orders/quote", Map.of("items", List.of(line(shirt, 7)))));
    assertThat(OutsideOrdersAndReturnsTest.<String>at(q, "$.items[0].problem")).isEqualTo("NOT_ENOUGH");
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(q, "$.items[0].available")).isEqualTo(6);
    assertError(place(tooFew, UUID.randomUUID()), 409, "INSUFFICIENT_STOCK");
    assertThat(stock(shirt)).isEqualTo("10/4");
  }

  // Returns

  @Test
  void aDefectiveItemIsReturnedAndRefundedWhileTheStockStaysAsItIs() throws Exception {
    String number = raviPaidOnline(2);
    delivered(number);
    assertThat(stock(shirt)).isEqualTo("8/0");
    MvcResult o = order(number);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(o, "$.allowedActions")).containsExactly("returnItems", "correct");
    String itemId = at(o, "$.items[0].id");

    UUID key = UUID.randomUUID();
    Map<String, Object> form = Map.of("reason", "DEFECTIVE", "description", "Seam open", "reportedOn", today().toString(),
        "items", List.of(Map.of("orderItemId", itemId, "quantity", 1)));
    MvcResult recorded = ok(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", form, key));
    assertThat(OutsideOrdersAndReturnsTest.<String>at(recorded, "$.returns[0].id")).isEqualTo(key.toString());
    assertThat(OutsideOrdersAndReturnsTest.<String>at(recorded, "$.returns[0].status")).isEqualTo("RECORDED");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(recorded, "$.returns[0].allowedActions"))
        .containsExactly("approve", "reject");
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(recorded, "$.returns[0].suggestedRefundPaise")).isEqualTo(84_900);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(recorded, "$.attention")).containsExactly("RETURN");
    // The same key again gives the same return; with other items it is refused.
    ok(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", form, key));
    assertError(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", Map.of("reason", "DEFECTIVE",
        "reportedOn", today().toString(), "items", List.of(Map.of("orderItemId", itemId, "quantity", 2))), key), 409, "KEY_REUSED");

    assertError(post("/admin/returns/" + key + "/receive", null), 409, "STATUS_CHANGED");
    ok(post("/admin/returns/" + key + "/approve", null));
    ok(post("/admin/returns/" + key + "/receive", null));
    MvcResult received = order(number);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(received, "$.returns[0].allowedActions"))
        .containsExactly("accept", "reject");

    loginGetsOld();
    assertError(post("/admin/returns/" + key + "/accept", Map.of("refundPaise", 84_900)), 403, "RECENT_LOGIN_REQUIRED");
    admin.login("admin");
    assertError(post("/admin/returns/" + key + "/accept", Map.of("refundPaise", 999_999)), 409, "REFUND_TOO_HIGH");
    MvcResult accepted = ok(post("/admin/returns/" + key + "/accept", Map.of("refundPaise", 84_900)));
    assertThat(OutsideOrdersAndReturnsTest.<String>at(accepted, "$.status")).isEqualTo("DELIVERED");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(accepted, "$.returns[0].status")).isEqualTo("ACCEPTED");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(accepted, "$.refunds[*].reason")).containsExactly("RETURN");
    assertThat(OutsideOrdersAndReturnsTest.<List<Integer>>at(accepted, "$.refunds[*].amountPaise")).containsExactly(84_900);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(accepted, "$.refunds[*].approvedByName")).containsExactly("Admin");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(accepted, "$.history[*].note")).contains(
        "Return recorded: 1 item, defective", "Return approved", "Returned items received",
        "Return accepted; ₹849 to be refunded");
    // Returned items never go back to stock, and a delivery with a return cannot be taken back.
    assertThat(stock(shirt)).isEqualTo("8/0");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(accepted, "$.allowedActions")).containsExactly("returnItems");
    // Ravi sees the return and the refund on his order.
    MvcResult his = ravi.get("/api/v1/orders/" + number);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(his, "$.returns[*].status")).containsExactly("ACCEPTED");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(his, "$.refunds[*].reason")).containsExactly("RETURN");
  }

  @Test
  void theSuggestedRefundTakesOffTheDiscountShareAndAddsDeliveryWhenEverythingComesBack() throws Exception {
    Map<String, Object> form = form();
    form.put("items", List.of(line(shirt, 1), line(cap, 1)));
    form.put("paymentMethod", "DIRECT");
    form.put("paymentReference", "Bank 9");
    form.put("discountPaise", 10_490L); // a tenth of the items total of ₹1,049
    form.put("discountReason", "Festival");
    String number = placed(form);
    delivered(number);
    MvcResult o = order(number);
    long delivery = ((Number) at(o, "$.deliveryChargePaise")).longValue();
    String shirtItem = at(o, "$.items[?(@.name == 'Shirt')].id").toString().replaceAll("[\\[\\]\"]", "");
    String capItem = at(o, "$.items[?(@.name == 'Cap')].id").toString().replaceAll("[\\[\\]\"]", "");

    MvcResult first = ok(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", Map.of("reason", "DAMAGED",
        "reportedOn", today().toString(), "items", List.of(Map.of("orderItemId", shirtItem, "quantity", 1))), UUID.randomUUID()));
    // ₹849 minus its tenth (₹84.90) is ₹764.10, rounded down to ₹764.
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(first, "$.returns[0].suggestedRefundPaise")).isEqualTo(76_400);
    MvcResult second = ok(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", Map.of("reason", "DAMAGED",
        "reportedOn", today().toString(), "items", List.of(Map.of("orderItemId", capItem, "quantity", 1))), UUID.randomUUID()));
    // ₹200 minus ₹20 is ₹180, and with this one everything is returned, so the delivery charge comes back too.
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(second, "$.returns[1].suggestedRefundPaise")).isEqualTo(18_000 + (int) delivery);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(second, "$.allowedActions")).doesNotContain("returnItems");
  }

  @Test
  void returnsFollowTheOrdersOwnPolicy() throws Exception {
    String number = raviPaidOnline(2);
    MvcResult o = order(number);
    String itemId = at(o, "$.items[0].id");
    Map<String, Object> one = Map.of("reason", "DEFECTIVE", "reportedOn", today().toString(),
        "items", List.of(Map.of("orderItemId", itemId, "quantity", 1)));
    assertError(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", one, UUID.randomUUID()), 409,
        "RETURN_NOT_ALLOWED");
    delivered(number);

    // The order keeps the policy it was bought under, whatever the shop's policy is now.
    jdbcClient.sql("update orders.customer_order set return_reasons = '{DEFECTIVE}', return_days = 3 where order_number = :n")
        .param("n", number).update();
    assertError(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", Map.of("reason", "WRONG_ITEM",
        "reportedOn", today().toString(), "items", List.of(Map.of("orderItemId", itemId, "quantity", 1))), UUID.randomUUID()),
        409, "RETURN_NOT_ALLOWED");
    jdbcClient.sql("update orders.customer_order set delivered_on = delivered_on - 5 where order_number = :n")
        .param("n", number).update();
    assertError(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", one, UUID.randomUUID()), 409,
        "RETURN_NOT_ALLOWED");
    // Reported on the second day after delivery is in time, even if it is entered later.
    Map<String, Object> inTime = Map.of("reason", "DEFECTIVE", "reportedOn", today().minusDays(3).toString(),
        "items", List.of(Map.of("orderItemId", itemId, "quantity", 2)));
    UUID first = UUID.randomUUID();
    ok(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", inTime, first));
    MvcResult tooMany = send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", Map.of("reason", "DEFECTIVE",
        "reportedOn", today().minusDays(3).toString(), "items", List.of(Map.of("orderItemId", itemId, "quantity", 1))),
        UUID.randomUUID());
    assertError(tooMany, 422, "VALIDATION_FAILED");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(tooMany, "$.fieldErrors[0].message"))
        .isEqualTo("Everything of this item has been returned already");

    assertError(post("/admin/returns/" + first + "/reject", Map.of("reason", "")), 422, "VALIDATION_FAILED");
    MvcResult rejected = ok(post("/admin/returns/" + first + "/reject", Map.of("reason", "Photo shows it was used")));
    assertThat(OutsideOrdersAndReturnsTest.<String>at(rejected, "$.returns[0].status")).isEqualTo("REJECTED");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(rejected, "$.returns[0].rejectionReason")).isEqualTo("Photo shows it was used");
    assertError(post("/admin/returns/" + first + "/approve", null), 409, "STATUS_CHANGED");
    // A rejected return no longer counts, so the items can be returned again.
    ok(send(admin, HttpMethod.POST, "/admin/orders/" + number + "/returns", inTime, UUID.randomUUID()));
    assertError(post("/admin/returns/" + UUID.randomUUID() + "/approve", null), 404, "NOT_FOUND");
  }

  // Refunds and money

  @Test
  void aPaidOrderThatWasNotDeliveredIsRefundedOnceWithoutTheDeliveryCharge() throws Exception {
    String number = raviPaidOnline(1);
    ok(post("/admin/orders/" + number + "/pack", null));
    ok(post("/admin/orders/" + number + "/book", Map.of("courierName", "Delhivery", "trackingNumber", "DL1")));
    ok(post("/admin/orders/" + number + "/ship", Map.of("pickedUpAt", Instant.now().minusSeconds(60).toString())));
    MvcResult lost = ok(post("/admin/orders/" + number + "/not-delivered", Map.of("outcome", "LOST", "note", "Lost")));
    long total = ((Number) at(lost, "$.totalPaise")).longValue();
    long delivery = ((Number) at(lost, "$.deliveryChargePaise")).longValue();
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(lost, "$.allowedActions"))
        .containsExactly("resendReplacement", "refund", "correct");
    assertThat(((Number) at(lost, "$.suggestedRefundPaise")).longValue()).isEqualTo(total - delivery);

    loginGetsOld();
    assertError(post("/admin/orders/" + number + "/refund", Map.of("amountPaise", 1000)), 403, "RECENT_LOGIN_REQUIRED");
    admin.login("admin");
    assertError(post("/admin/orders/" + number + "/refund", Map.of("amountPaise", 0)), 422, "VALIDATION_FAILED");
    assertError(post("/admin/orders/" + number + "/refund", Map.of("amountPaise", total + 1)), 409, "REFUND_TOO_HIGH");
    MvcResult refunded = ok(post("/admin/orders/" + number + "/refund", Map.of("amountPaise", total - delivery)));
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(refunded, "$.refunds[*].reason")).containsExactly("FAILED_DELIVERY");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(refunded, "$.allowedActions")).isEmpty();
    assertThat(OutsideOrdersAndReturnsTest.<Object>at(refunded, "$.suggestedRefundPaise")).isNull();
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(refunded, "$.attention")).isEmpty();
    assertError(post("/admin/orders/" + number + "/refund", Map.of("amountPaise", 100)), 409, "STATUS_CHANGED");
    assertError(post("/admin/orders/" + number + "/resend", Map.of("replacement", true)), 409, "STATUS_CHANGED");
  }

  @Test
  void theCashTheCourierPaysIsEnteredAndThenTheDeliveryStays() throws Exception {
    String number = placed(form());
    delivered(number);
    MvcResult o = order(number);
    String paymentId = at(o, "$.payments[0].id");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(o, "$.payments[0].allowedActions")).containsExactly("received");
    assertError(post("/admin/payments/" + paymentId + "/received", Map.of("reference", " ")), 422, "VALIDATION_FAILED");
    assertError(post("/admin/payments/" + UUID.randomUUID() + "/received", Map.of("reference", "x")), 404, "NOT_FOUND");
    MvcResult paid = ok(post("/admin/payments/" + paymentId + "/received", Map.of("reference", "Delhivery remittance 77")));
    assertThat(OutsideOrdersAndReturnsTest.<String>at(paid, "$.payments[0].status")).isEqualTo("RECEIVED");
    assertThat(OutsideOrdersAndReturnsTest.<List<?>>at(paid, "$.payments[0].allowedActions")).isEmpty();
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(paid, "$.allowedActions")).containsExactly("returnItems");
    assertError(post("/admin/payments/" + paymentId + "/received", Map.of("reference", "again")), 409, "STATUS_CHANGED");
  }

  @Test
  void aManualRefundWaitsForTheTransferAndAFailedOneCanBeTriedAgain() throws Exception {
    Map<String, Object> form = form();
    form.put("paymentMethod", "DIRECT");
    form.put("paymentReference", "Bank 5");
    String number = placed(form);
    MvcResult cancelled = ok(post("/admin/orders/" + number + "/cancel", Map.of("note", "Customer changed mind")));
    String refundId = at(cancelled, "$.refunds[0].id");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(cancelled, "$.refunds[0].method")).isEqualTo("MANUAL");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(cancelled, "$.refunds[0].allowedActions")).containsExactly("sent");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(cancelled, "$.attention")).containsExactly("REFUND");

    loginGetsOld();
    assertError(post("/admin/refunds/" + refundId + "/sent", Map.of("transferReference", "NEFT 1")), 403,
        "RECENT_LOGIN_REQUIRED");
    admin.login("admin");
    assertError(post("/admin/refunds/" + refundId + "/retry", null), 409, "STATUS_CHANGED");
    MvcResult sent = ok(post("/admin/refunds/" + refundId + "/sent", Map.of("transferReference", "NEFT 1")));
    assertThat(OutsideOrdersAndReturnsTest.<String>at(sent, "$.refunds[0].status")).isEqualTo("SENT");
    assertThat(OutsideOrdersAndReturnsTest.<String>at(sent, "$.refunds[0].transferReference")).isEqualTo("NEFT 1");
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(sent, "$.attention")).isEmpty();

    // An online refund that the provider gave up on.
    String online = raviPaidOnline(1);
    String onlineRefund = at(ok(post("/admin/orders/" + online + "/cancel", Map.of("note", "Out of stock"))), "$.refunds[0].id");
    jdbcClient.sql("update payments.refund set status = 'FAILED', attempts = 5, failure_reason = 'Bank down' where id = :id")
        .param("id", UUID.fromString(onlineRefund)).update();
    MvcResult failed = order(online);
    assertThat(OutsideOrdersAndReturnsTest.<List<String>>at(failed, "$.refunds[0].allowedActions")).containsExactly("retry", "sent");
    MvcResult retried = ok(post("/admin/refunds/" + onlineRefund + "/retry", null));
    assertThat(OutsideOrdersAndReturnsTest.<String>at(retried, "$.refunds[0].status")).isEqualTo("REQUESTED");
    assertThat(OutsideOrdersAndReturnsTest.<Integer>at(retried, "$.refunds[0].attempts")).isZero();
  }
}

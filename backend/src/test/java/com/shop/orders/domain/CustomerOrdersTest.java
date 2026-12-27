package com.shop.orders.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.TestOrders;
import com.shop.payments.PaymentSucceeded;
import com.shop.settings.SettingsApi;
import com.shop.shared.Ids;
import com.shop.shared.TenantContext;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Ravi places, pays and cancels orders, as the website does it. Payments arrive as signed messages. */
@ShopTest
@AutoConfigureMockMvc
class CustomerOrdersTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired SettingsApi settingsApi;
  @Autowired OrderExpiry orderExpiry;
  @Autowired PaymentResults paymentResults;
  @Autowired TransactionTemplate transactionTemplate;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser ravi;
  UUID shirt;
  UUID bottle;
  String address;

  @BeforeEach
  void raviHasACartAndAnAddress() throws Exception {
    shirt = variant("Shirt", 84_900, 10);
    bottle = variant("Bottle", 10_000, 3);
    jdbcClient.sql("insert into delivery.service_area (pin_code, active) values ('560038', true), ('110001', false)").update();
    ravi = new Browser(mockMvc);
    ravi.login("ravi");
    address = address(ravi, "560038");
    put(shirt, 2);
  }

  @AfterEach
  void cleanUp() {
    eventsDone();
    settingsApi.update(Map.of("delivery.charge-paise", "2000", "payments.online-enabled", "true", "payments.cod-enabled", "true",
        "payments.cod-max-paise", "500000"), null);
    jdbcClient.sql("delete from orders.order_item").update();
    jdbcClient.sql("delete from orders.order_history").update();
    TestOrders.deleteAll(jdbcClient);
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

  private MvcResult post(String path) throws Exception {
    return send(ravi, HttpMethod.POST, path, null, null);
  }

  private void put(UUID variant, int quantity) throws Exception {
    assertThat(send(ravi, HttpMethod.PUT, "/cart/items/" + variant, Map.of("quantity", quantity), null)
        .getResponse().getStatus()).isEqualTo(200);
  }

  private String address(Browser browser, String pin) throws Exception {
    return at(send(browser, HttpMethod.POST, "/addresses", Map.of("recipientName", "Ravi Kumar", "phone", "9876500001",
        "line1", "12 Main Road", "city", "Bengaluru", "state", "KARNATAKA", "pinCode", pin), null), "$.id");
  }

  private Map<String, Object> form(String method, long total) {
    Map<String, Object> form = new HashMap<>();
    form.put("addressId", address);
    form.put("paymentMethod", method);
    form.put("expectedTotalPaise", total);
    return form;
  }

  private MvcResult place(String method, long total) throws Exception {
    return send(ravi, HttpMethod.POST, "/orders", form(method, total), UUID.randomUUID());
  }

  /** The order number. The cart holds 2 shirts unless a test changed it. */
  private String placed(String method) throws Exception {
    long total = ((Number) at(send(ravi, HttpMethod.POST, "/checkout/quote", form(method, 0), null), "$.totalPaise")).longValue();
    MvcResult r = place(method, total);
    assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(201);
    return at(r, "$.orderNumber");
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
  }

  private static void assertError(MvcResult r, int status, String code) throws Exception {
    assertThat(r.getResponse().getStatus()).isEqualTo(status);
    assertThat(CustomerOrdersTest.<String>at(r, "$.code")).isEqualTo(code);
  }

  private MvcResult order(String number) throws Exception {
    return ravi.get("/api/v1/orders/" + number);
  }

  private String status(String number) {
    return jdbcClient.sql("select status || coalesce('/' || cancel_reason, '') from orders.customer_order where order_number = :n")
        .param("n", number).query(String.class).single();
  }

  /** On hand / reserved. */
  private String stock(UUID variant) {
    return jdbcClient.sql("select on_hand || '/' || reserved from inventory.stock_level where variant_id = :id")
        .param("id", variant).query(String.class).single();
  }

  private int cartItems() throws Exception {
    return ((List<?>) at(ravi.get("/api/v1/cart"), "$.items")).size();
  }

  private List<String> attempts(String number) {
    return jdbcClient.sql("select provider_order_ref from payments.payment where order_number = :n order by id")
        .param("n", number).query(String.class).list();
  }

  /** The provider tells the shop that this attempt was paid or failed. */
  private void providerSays(String type, String attempt) throws Exception {
    long amount = jdbcClient.sql("select amount_paise from payments.payment where provider_order_ref = :ref")
        .param("ref", attempt).query(Long.class).single();
    byte[] body = jsonMapper.writeValueAsBytes(Map.of("eventId", UUID.randomUUID().toString(), "type", type,
        "paymentRef", attempt, "amountPaise", amount));
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    assertThat(mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/payments/webhook/simulator").contentType("application/json")
        .header("X-Signature", HexFormat.of().formatHex(mac.doFinal(body))).content(body)).andReturn().getResponse().getStatus())
        .isEqualTo(200);
  }

  private void paid(String number) throws Exception {
    providerSays("PAYMENT_SUCCEEDED", attempts(number).getLast());
    eventsDone();
  }

  private void eventsDone() {
    TestOrders.eventsDone(jdbcClient);
  }

  private String refunds(String number) {
    return jdbcClient.sql("""
            select coalesce(string_agg(r.reason || ' ' || r.amount_paise, ', ' order by r.id), '') from payments.refund r
            join payments.payment p on p.id = r.payment_id where p.order_number = :n""")
        .param("n", number).query(String.class).single();
  }

  private void expire(String number) {
    jdbcClient.sql("update orders.customer_order set expires_at = now() - interval '1 second' where order_number = :n")
        .param("n", number).update();
    orderExpiry.expireOrders();
  }

  private void assertStockAddsUp() {
    assertThat(jdbcClient.sql("""
            select count(*) from inventory.stock_level s where s.reserved <>
              (select coalesce(sum(quantity), 0) from inventory.stock_reservation r
               where r.variant_id = s.variant_id and r.status in ('HELD', 'CONFIRMED'))""").query(Long.class).single()).isZero();
  }

  // Quote

  @Test
  void theQuoteShowsChargeTotalAndMethods() throws Exception {
    MvcResult quote = send(ravi, HttpMethod.POST, "/checkout/quote", Map.of("addressId", address), null);
    assertThat(CustomerOrdersTest.<Integer>at(quote, "$.totalPaise")).isEqualTo(169_800);
    assertThat(CustomerOrdersTest.<Integer>at(quote, "$.deliveryChargePaise")).isZero();
    assertThat(CustomerOrdersTest.<Boolean>at(quote, "$.areaServed")).isTrue();
    assertThat(CustomerOrdersTest.<List<Boolean>>at(quote, "$.paymentMethods[*].allowed")).containsExactly(true, true);

    send(ravi, HttpMethod.DELETE, "/cart/items/" + shirt, null, null);
    put(bottle, 1);
    settingsApi.update(Map.of("payments.online-enabled", "false", "payments.cod-max-paise", "10000"), null);
    MvcResult small = send(ravi, HttpMethod.POST, "/checkout/quote", Map.of(), null);
    assertThat(CustomerOrdersTest.<Integer>at(small, "$.totalPaise")).isEqualTo(12_000);
    assertThat(CustomerOrdersTest.<Object>at(small, "$.areaServed")).isNull();
    assertThat(CustomerOrdersTest.<List<String>>at(small, "$.paymentMethods[*].reason")).containsExactly("DISABLED", "ABOVE_COD_LIMIT");
  }

  // Placing

  @Test
  void aCashOrderReservesTheItemsAndEmptiesTheCart() throws Exception {
    MvcResult r = place("COD", 169_800);
    assertThat(r.getResponse().getStatus()).isEqualTo(201);
    String number = at(r, "$.orderNumber");
    assertThat(number).matches("\\d{6}-\\d{4}");
    assertThat(CustomerOrdersTest.<String>at(r, "$.status")).isEqualTo("AWAITING_CONFIRMATION");
    assertThat(CustomerOrdersTest.<Object>at(r, "$.paymentUrl")).isNull();
    assertThat(stock(shirt)).isEqualTo("10/2");
    assertThat(cartItems()).isZero();
    MvcResult order = order(number);
    assertThat(CustomerOrdersTest.<String>at(order, "$.paymentStatus")).isEqualTo("PENDING");
    assertThat(CustomerOrdersTest.<List<String>>at(order, "$.allowedActions")).containsExactly("cancel");
    assertThat(CustomerOrdersTest.<String>at(order, "$.address.line1")).isEqualTo("12 Main Road");
    assertThat(CustomerOrdersTest.<List<String>>at(order, "$.timeline[*].status")).containsExactly("AWAITING_CONFIRMATION");
    assertStockAddsUp();
  }

  @Test
  void anOnlineOrderKeepsTheCartUntilItIsPaid() throws Exception {
    MvcResult r = place("ONLINE", 169_800);
    String number = at(r, "$.orderNumber");
    assertThat(CustomerOrdersTest.<String>at(r, "$.paymentUrl")).startsWith("http://localhost:3000/api/v1/dev/pay/");
    assertThat(status(number)).isEqualTo("AWAITING_PAYMENT");
    assertThat(stock(shirt)).isEqualTo("10/2");
    assertThat(cartItems()).isEqualTo(1);
    assertThat(CustomerOrdersTest.<List<String>>at(order(number), "$.allowedActions")).containsExactly("pay", "cancel");

    paid(number);
    MvcResult order = order(number);
    assertThat(CustomerOrdersTest.<String>at(order, "$.status")).isEqualTo("CONFIRMED");
    assertThat(CustomerOrdersTest.<String>at(order, "$.paymentStatus")).isEqualTo("PAID");
    assertThat(CustomerOrdersTest.<Object>at(order, "$.expiresAt")).isNull();
    assertThat(CustomerOrdersTest.<List<String>>at(order, "$.timeline[*].status")).containsExactly("AWAITING_PAYMENT", "CONFIRMED");
    assertThat(cartItems()).isZero();
    assertThat(stock(shirt)).isEqualTo("10/2");
    assertStockAddsUp();
  }

  @Test
  void aDoubleClickGivesOneOrder() throws Exception {
    UUID key = UUID.randomUUID();
    Set<String> numbers = new HashSet<>();
    try (var pool = Executors.newFixedThreadPool(6)) {
      List<Callable<String>> clicks = new ArrayList<>();
      for (int i = 0; i < 6; i++) {
        clicks.add(() -> at(send(ravi, HttpMethod.POST, "/orders", form("COD", 169_800), key), "$.orderNumber"));
      }
      for (var click : pool.invokeAll(clicks)) {
        numbers.add(click.get());
      }
    }
    assertThat(numbers).hasSize(1);
    assertThat(stock(shirt)).isEqualTo("10/2");
    assertError(send(ravi, HttpMethod.POST, "/orders", form("ONLINE", 169_800), key), 409, "KEY_REUSED");

    Browser priya = new Browser(mockMvc);
    priya.login("priya");
    MvcResult other = send(priya, HttpMethod.POST, "/orders", form("COD", 169_800), key);
    assertError(other, 409, "KEY_REUSED");
    assertThat(other.getResponse().getContentAsString()).doesNotContain(numbers.iterator().next());
  }

  @Test
  void aChangedTotalAsksAgainWithTheNewQuote() throws Exception {
    jdbcClient.sql("update catalogue.product set price_paise = 89900 where id = :id").param("id", shirt).update();
    MvcResult changed = place("COD", 169_800);
    assertError(changed, 409, "TOTAL_CHANGED");
    assertThat(CustomerOrdersTest.<Integer>at(changed, "$.details.totalPaise")).isEqualTo(179_800);
    assertThat(stock(shirt)).isEqualTo("10/0");
    assertThat(place("COD", 179_800).getResponse().getStatus()).isEqualTo(201);
  }

  @Test
  void refusesWhatCannotBeOrdered() throws Exception {
    assertThat(send(ravi, HttpMethod.POST, "/orders", form("COD", 169_800), null).getResponse().getStatus()).isEqualTo(400);
    assertError(place("DIRECT", 169_800), 422, "VALIDATION_FAILED");

    String served = address;
    address = address(ravi, "110001"); // known but switched off
    assertError(place("COD", 169_800), 409, "AREA_NOT_SERVED");
    address = served;

    settingsApi.update(Map.of("payments.cod-max-paise", "100000"), null);
    MvcResult limit = place("COD", 169_800);
    assertError(limit, 409, "PAYMENT_METHOD_NOT_ALLOWED");
    assertThat(CustomerOrdersTest.<String>at(limit, "$.details.reason")).isEqualTo("ABOVE_COD_LIMIT");
    settingsApi.update(Map.of("payments.online-enabled", "false"), null);
    assertThat(CustomerOrdersTest.<String>at(place("ONLINE", 169_800), "$.details.reason")).isEqualTo("DISABLED");
    settingsApi.update(Map.of("payments.cod-max-paise", "500000"), null);

    jdbcClient.sql("update inventory.stock_level set on_hand = 1 where variant_id = :id").param("id", shirt).update();
    MvcResult tooFew = place("COD", 169_800);
    assertError(tooFew, 409, "INSUFFICIENT_STOCK");
    assertThat(CustomerOrdersTest.<List<String>>at(tooFew, "$.details.variantIds")).containsExactly(shirt.toString());
    jdbcClient.sql("update catalogue.product set status = 'ARCHIVED' where id = :id").param("id", shirt).update();
    assertError(place("COD", 169_800), 409, "ITEM_NOT_SOLD");
    send(ravi, HttpMethod.DELETE, "/cart/items/" + shirt, null, null);
    assertError(place("COD", 0), 409, "CART_EMPTY");
    assertThat(jdbcClient.sql("select count(*) from orders.customer_order").query(Long.class).single()).isZero();
  }

  @Test
  void theLastItemGoesToOneOfTwoCustomers() throws Exception {
    jdbcClient.sql("update inventory.stock_level set on_hand = 2 where variant_id = :id").param("id", shirt).update();
    Browser priya = new Browser(mockMvc);
    priya.login("priya");
    Map<String, Object> priyasForm = form("COD", 169_800);
    priyasForm.put("addressId", address(priya, "560038"));
    send(priya, HttpMethod.PUT, "/cart/items/" + shirt, Map.of("quantity", 2), null);
    List<Integer> results = new ArrayList<>();
    try (var pool = Executors.newFixedThreadPool(2)) {
      for (var f : pool.invokeAll(List.<Callable<Integer>>of(
          () -> place("COD", 169_800).getResponse().getStatus(),
          () -> send(priya, HttpMethod.POST, "/orders", priyasForm, UUID.randomUUID()).getResponse().getStatus()))) {
        results.add(f.get());
      }
    }
    assertThat(results).containsExactlyInAnyOrder(201, 409);
    assertThat(stock(shirt)).isEqualTo("2/2");
  }

  @Test
  void aNewOrderReplacesTheUnpaidOneAndItsItemsAreStillAvailable() throws Exception {
    put(shirt, 10);
    String first = placed("ONLINE");
    assertThat(stock(shirt)).isEqualTo("10/10");
    String second = placed("ONLINE"); // all 10 are held by Ravi's own first order
    assertThat(status(first)).isEqualTo("CANCELLED/REPLACED");
    assertThat(status(second)).isEqualTo("AWAITING_PAYMENT");
    assertThat(stock(shirt)).isEqualTo("10/10");
    assertStockAddsUp();
  }

  @Test
  void theOrderKeepsWhatWasOrdered() throws Exception {
    String number = placed("COD");
    jdbcClient.sql("update catalogue.product set name = 'New name', price_paise = 100 where id = :id").param("id", shirt).update();
    settingsApi.update(Map.of("orders.return-days", "30"), null);
    jdbcClient.sql("delete from customer.address").update();
    MvcResult order = order(number);
    assertThat(CustomerOrdersTest.<String>at(order, "$.items[0].name")).isEqualTo("Shirt");
    assertThat(CustomerOrdersTest.<Integer>at(order, "$.items[0].unitPricePaise")).isEqualTo(84_900);
    assertThat(CustomerOrdersTest.<Integer>at(order, "$.returnPolicy.days")).isEqualTo(7);
    assertThat(CustomerOrdersTest.<String>at(order, "$.address.recipientName")).isEqualTo("Ravi Kumar");
    assertThat(jdbcClient.sql("select sku from orders.order_item").query(String.class).single()).isEqualTo("SKU-Shirt");
    settingsApi.update(Map.of("orders.return-days", "7"), null);
  }

  // Paying again

  @Test
  void payAgainOpensTheSamePageOrANewAttemptAfterAFailure() throws Exception {
    String number = placed("ONLINE");
    String first = at(post("/orders/" + number + "/payments"), "$.paymentUrl");
    assertThat(first).endsWith(attempts(number).getFirst());
    providerSays("PAYMENT_FAILED", attempts(number).getFirst());
    assertThat(CustomerOrdersTest.<String>at(order(number), "$.paymentStatus")).isEqualTo("NOT_COMPLETED");
    assertThat(CustomerOrdersTest.<String>at(post("/orders/" + number + "/payments"), "$.paymentUrl")).isNotEqualTo(first);
    assertThat(attempts(number)).hasSize(2);
    paid(number);
    assertThat(status(number)).isEqualTo("CONFIRMED");
    assertError(post("/orders/" + number + "/payments"), 409, "STATUS_CHANGED");
  }

  @Test
  void afterTheTimeLimitNobodyCanPayAgain() throws Exception {
    String number = placed("ONLINE");
    jdbcClient.sql("update orders.customer_order set expires_at = now() - interval '1 second'").update();
    assertError(post("/orders/" + number + "/payments"), 409, "ORDER_EXPIRED");
    assertThat(CustomerOrdersTest.<List<String>>at(order(number), "$.allowedActions")).containsExactly("cancel");
    orderExpiry.expireOrders();
    assertError(post("/orders/" + number + "/payments"), 409, "ORDER_EXPIRED");
  }

  @Test
  void theCheckAfterComingBackFindsAPaymentWithoutMessage() throws Exception {
    String number = placed("ONLINE");
    assertThat(CustomerOrdersTest.<String>at(post("/orders/" + number + "/payments/check"), "$.paymentStatus")).isEqualTo("PENDING");
    jdbcClient.sql("update payments.simulator_payment set status = 'PAID'").update();
    assertThat(CustomerOrdersTest.<String>at(post("/orders/" + number + "/payments/check"), "$.paymentStatus")).isEqualTo("PAID");
    eventsDone();
    assertThat(status(number)).isEqualTo("CONFIRMED");
  }

  // Cancelling and expiring

  @Test
  void cancellingGivesTheItemsBackAndRefundsWhatWasPaid() throws Exception {
    String number = placed("ONLINE");
    paid(number);
    MvcResult cancelled = post("/orders/" + number + "/cancel");
    assertThat(CustomerOrdersTest.<String>at(cancelled, "$.status")).isEqualTo("CANCELLED");
    assertThat(CustomerOrdersTest.<String>at(cancelled, "$.cancelReason")).isEqualTo("BY_CUSTOMER");
    assertThat(CustomerOrdersTest.<List<Integer>>at(cancelled, "$.refunds[*].amountPaise")).containsExactly(169_800);
    assertThat(stock(shirt)).isEqualTo("10/0");
    assertError(post("/orders/" + number + "/cancel"), 409, "STATUS_CHANGED");
    assertThat(refunds(number)).isEqualTo("CANCELLED 169800");
    assertStockAddsUp();
  }

  @Test
  void unpaidAndCashOrdersAreCancelledWithoutARefund() throws Exception {
    String online = placed("ONLINE");
    post("/orders/" + online + "/cancel");
    assertThat(CustomerOrdersTest.<String>at(order(online), "$.paymentStatus")).isEqualTo("NOT_COMPLETED");
    String cash = placed("COD");
    post("/orders/" + cash + "/cancel");
    assertThat(CustomerOrdersTest.<String>at(order(cash), "$.paymentStatus")).isEqualTo("NOT_COLLECTED");
    assertThat(refunds(online) + refunds(cash)).isEmpty();
    assertThat(stock(shirt)).isEqualTo("10/0");
  }

  @Test
  void aPackedOrderCannotBeCancelledByTheCustomer() throws Exception {
    String number = placed("COD");
    jdbcClient.sql("update orders.customer_order set status = 'PACKED', expires_at = null").update();
    assertThat(CustomerOrdersTest.<List<String>>at(order(number), "$.allowedActions")).isEmpty();
    assertError(post("/orders/" + number + "/cancel"), 409, "STATUS_CHANGED");
    assertThat(stock(shirt)).isEqualTo("10/2");
  }

  @Test
  void ordersExpireAndGiveTheItemsBack() throws Exception {
    String cash = placed("COD");
    orderExpiry.expireOrders();
    assertThat(status(cash)).isEqualTo("AWAITING_CONFIRMATION");
    expire(cash);
    assertThat(status(cash)).isEqualTo("CANCELLED/EXPIRED");
    put(shirt, 3);
    String online = placed("ONLINE");
    expire(online);
    assertThat(status(online)).isEqualTo("CANCELLED/EXPIRED");
    assertThat(stock(shirt)).isEqualTo("10/0");
    assertThat(cartItems()).isEqualTo(1); // so the customer can try again
    assertStockAddsUp();
  }

  // Late and double payments

  @Test
  void aLatePaymentRevivesAnExpiredOrderWhileTheItemsAreThere() throws Exception {
    String number = placed("ONLINE");
    expire(number);
    paid(number);
    assertThat(status(number)).isEqualTo("CONFIRMED");
    assertThat(stock(shirt)).isEqualTo("10/2");
    assertThat(refunds(number)).isEmpty();
    assertThat(cartItems()).isZero();
    assertStockAddsUp();
    post("/orders/" + number + "/cancel"); // the new reservation is released, and the late payment refunded
    assertThat(stock(shirt)).isEqualTo("10/0");
    assertThat(refunds(number)).isEqualTo("CANCELLED 169800");
  }

  @Test
  void aLatePaymentIsRefundedWhenTheItemsAreGone() throws Exception {
    String number = placed("ONLINE");
    expire(number);
    jdbcClient.sql("update inventory.stock_level set on_hand = 1 where variant_id = :id").param("id", shirt).update();
    paid(number);
    assertThat(status(number)).isEqualTo("CANCELLED/EXPIRED");
    assertThat(refunds(number)).isEqualTo("LATE_PAYMENT 169800");
    assertThat(stock(shirt)).isEqualTo("1/0");
  }

  @Test
  void aLatePaymentIsRefundedWhenThereIsANewerOrder() throws Exception {
    String old = placed("ONLINE");
    expire(old);
    String newer = placed("COD");
    paid(old);
    assertThat(status(old)).isEqualTo("CANCELLED/EXPIRED");
    assertThat(refunds(old)).isEqualTo("LATE_PAYMENT 169800");
    assertThat(status(newer)).isEqualTo("AWAITING_CONFIRMATION");
  }

  @Test
  void aPaymentForACancelledOrReplacedOrderIsRefunded() throws Exception {
    String cancelled = placed("ONLINE");
    post("/orders/" + cancelled + "/cancel");
    paid(cancelled);
    assertThat(status(cancelled)).isEqualTo("CANCELLED/BY_CUSTOMER");
    assertThat(refunds(cancelled)).isEqualTo("LATE_PAYMENT 169800");

    String replaced = placed("ONLINE");
    placed("ONLINE");
    paid(replaced);
    assertThat(status(replaced)).isEqualTo("CANCELLED/REPLACED");
    assertThat(refunds(replaced)).isEqualTo("LATE_PAYMENT 169800");
    assertStockAddsUp();
  }

  @Test
  void aSecondPaymentForAPaidOrderIsRefunded() throws Exception {
    String number = placed("ONLINE");
    providerSays("PAYMENT_FAILED", attempts(number).getFirst());
    post("/orders/" + number + "/payments");
    paid(number);
    providerSays("PAYMENT_SUCCEEDED", attempts(number).getFirst()); // the first one went through after all
    eventsDone();
    assertThat(status(number)).isEqualTo("CONFIRMED");
    assertThat(refunds(number)).isEqualTo("DUPLICATE_PAYMENT 169800");
    assertThat(CustomerOrdersTest.<String>at(order(number), "$.paymentStatus")).isEqualTo("PAID");
  }

  @Test
  void handlingTheSamePaymentTwiceChangesNothing() throws Exception {
    String number = placed("ONLINE");
    paid(number);
    UUID order = jdbcClient.sql("select id from orders.customer_order where order_number = :n").param("n", number).query(UUID.class).single();
    UUID payment = jdbcClient.sql("select payment_id from orders.customer_order where id = :id").param("id", order).query(UUID.class).single();
    transactionTemplate.executeWithoutResult(tx -> paymentResults.on(new PaymentSucceeded(payment, order)));
    assertThat(refunds(number)).isEmpty();
    assertThat(CustomerOrdersTest.<List<String>>at(order(number), "$.timeline[*].status")).containsExactly("AWAITING_PAYMENT", "CONFIRMED");

    post("/orders/" + number + "/cancel");
    transactionTemplate.executeWithoutResult(tx -> paymentResults.on(new PaymentSucceeded(payment, order)));
    assertThat(refunds(number)).isEqualTo("CANCELLED 169800");
  }

  @Test
  void payingAndCancellingAtTheSameMomentNeverKeepsTheMoneyOfACancelledOrder() throws Exception {
    for (int i = 0; i < 8; i++) {
      put(shirt, 2);
      String number = placed("ONLINE");
      try (var pool = Executors.newFixedThreadPool(2)) {
        for (var f : pool.invokeAll(List.<Callable<Void>>of(
            () -> {
              TenantContext.set(TenantContext.DEFAULT_TENANT);
              try {
                providerSays("PAYMENT_SUCCEEDED", attempts(number).getFirst());
                return null;
              } finally {
                TenantContext.clear();
              }
            },
            () -> {
              TenantContext.set(TenantContext.DEFAULT_TENANT);
              try {
                post("/orders/" + number + "/cancel");
                return null;
              } finally {
                TenantContext.clear();
              }
            }))) {
          f.get();
        }
      }
      eventsDone();
      assertThat(status(number)).isEqualTo("CANCELLED/BY_CUSTOMER");
      assertThat(refunds(number)).isIn("CANCELLED 169800", "LATE_PAYMENT 169800");
      assertThat(stock(shirt)).isEqualTo("10/0");
      assertStockAddsUp();
    }
  }

  // Only one's own

  @Test
  void ravisListHasOnlyHisOrdersNewestFirst() throws Exception {
    String first = placed("COD");
    put(shirt, 3);
    String second = placed("COD");
    MvcResult list = ravi.get("/api/v1/orders");
    assertThat(CustomerOrdersTest.<List<String>>at(list, "$.items[*].orderNumber")).containsExactly(second, first);
    assertThat(CustomerOrdersTest.<List<Integer>>at(list, "$.items[*].itemCount")).containsExactly(3, 2);

    Browser priya = new Browser(mockMvc);
    priya.login("priya");
    assertThat(CustomerOrdersTest.<List<?>>at(priya.get("/api/v1/orders"), "$.items")).isEmpty();
    assertThat(priya.get("/api/v1/orders/" + first).getResponse().getStatus()).isEqualTo(404);
    send(priya, HttpMethod.PUT, "/cart/items/" + shirt, Map.of("quantity", 2), null);
    // Ravi's address is not Priya's to order to.
    assertError(send(priya, HttpMethod.POST, "/orders", form("COD", 169_800), UUID.randomUUID()), 404, "NOT_FOUND");
    assertError(send(priya, HttpMethod.POST, "/checkout/quote", Map.of("addressId", address), null), 404, "NOT_FOUND");
  }
}

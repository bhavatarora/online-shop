package com.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Isolation between customers and roles. It reads the list of endpoints from the application and
 * fails if a new one is not covered:
 * <ul>
 *   <li>every /admin endpoint returns 401 for a visitor and 403 for a customer;</li>
 *   <li>every customer endpoint returns 401 for a visitor;</li>
 *   <li>every customer endpoint that takes the ID of an address, order or notification must be listed in
 *       {@link #CALLS_WITH_ANOTHER_CUSTOMERS_ID}, where Ravi calls it with Priya's ID and gets 404.</li>
 * </ul>
 */
@ShopTest
@AutoConfigureMockMvc
class IsolationTest {

  static final Set<String> PUBLIC = Set.of(
      "GET /api/v1/shop-info",
      "GET /api/v1/home",
      "POST /api/v1/cart/preview",
      "POST /api/v1/payments/webhook/{provider}",
      "POST /api/v1/payments/webhook/{provider}/{tenantId}",
      "GET /api/v1/dev/pay/{ref}",
      "POST /api/v1/dev/pay/{ref}",
      "GET /api/v1/products",
      "GET /api/v1/products/{slug}",
      "GET /api/v1/product-urls",
      "GET /api/v1/me",
      "GET /api/v1/media/products/{productId}/{imageId}/{width}.jpg",
      "GET /api/v1/auth/google",
      "GET /api/v1/dev/google",
      "POST /api/v1/dev/google");

  static final Set<String> CUSTOMER = Set.of(
      "POST /api/v1/auth/logout",
      "POST /api/v1/auth/logout-all",
      "GET /api/v1/account",
      "PUT /api/v1/account",
      "GET /api/v1/addresses",
      "POST /api/v1/addresses",
      "GET /api/v1/cart",
      "POST /api/v1/checkout/quote", // CustomerOrdersTest sends another customer's address
      "POST /api/v1/orders",
      "GET /api/v1/orders",
      "POST /api/v1/cart/merge",
      "GET /api/v1/notifications",
      "POST /api/v1/notifications/read-all",
      "GET /api/v1/events",
      "GET /api/v1/stock-alerts",
      "DELETE /api/v1/account");

  /** The ID is a product's, which everyone may know. CartTest checks that Ravi cannot see or change Priya's cart. */
  static final Set<String> WITH_A_PRODUCT_ID = Set.of(
      "PUT /api/v1/cart/items/{variantId}",
      "DELETE /api/v1/cart/items/{variantId}",
      "PUT /api/v1/stock-alerts/{variantId}",
      "DELETE /api/v1/stock-alerts/{variantId}");

  /**
   * Customer endpoints with an ID in the path or body: how Ravi calls them with Priya's ID. Each must give 404 and
   * change nothing.
   */
  static final Map<String, String> CALLS_WITH_ANOTHER_CUSTOMERS_ID = Map.of(
      "PUT /api/v1/addresses/{id}", "address",
      "DELETE /api/v1/addresses/{id}", "address",
      "GET /api/v1/orders/{n}", "order",
      "POST /api/v1/orders/{n}/cancel", "order",
      "POST /api/v1/orders/{n}/payments", "order",
      "POST /api/v1/orders/{n}/payments/check", "order",
      "POST /api/v1/notifications/{id}/read", "notification");

  @Autowired MockMvc mockMvc;
  @Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc;

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  RequestMappingHandlerMapping mappings;

  /** "METHOD /path" for every API endpoint of the application, without the API description pages. */
  private Set<String> endpoints() {
    Set<String> all = new TreeSet<>();
    mappings.getHandlerMethods().forEach((info, method) -> {
      for (String path : info.getPatternValues()) {
        if (!path.startsWith("/api/") || path.startsWith("/api/v1/openapi") || path.startsWith("/api/v1/swagger-ui")) {
          continue;
        }
        Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
        for (RequestMethod m : methods.isEmpty() ? Set.of(RequestMethod.GET) : methods) {
          all.add(m.name() + " " + path);
        }
      }
    });
    return all;
  }

  private static boolean isAdmin(String endpoint) {
    return endpoint.split(" ")[1].startsWith("/api/v1/admin/");
  }

  @Test
  void everyEndpointIsCovered() {
    List<String> uncovered = new ArrayList<>();
    for (String endpoint : endpoints()) {
      boolean covered = isAdmin(endpoint) || PUBLIC.contains(endpoint) || CUSTOMER.contains(endpoint)
          || WITH_A_PRODUCT_ID.contains(endpoint)
          || CALLS_WITH_ANOTHER_CUSTOMERS_ID.containsKey(endpoint);
      if (!covered) {
        uncovered.add(endpoint);
      }
    }
    assertThat(uncovered).as("Endpoints missing from IsolationTest: classify each one").isEmpty();
    assertThat(endpoints()).containsAll(PUBLIC).containsAll(CUSTOMER).containsAll(WITH_A_PRODUCT_ID);
  }

  @Test
  void customerEndpointsWithAnIdAreListedForTheRaviAndPriyaCheck() {
    for (String endpoint : endpoints()) {
      if (!isAdmin(endpoint) && !PUBLIC.contains(endpoint) && !WITH_A_PRODUCT_ID.contains(endpoint) && endpoint.contains("{")) {
        assertThat(CALLS_WITH_ANOTHER_CUSTOMERS_ID).as(endpoint + " takes an ID").containsKey(endpoint);
      }
    }
  }

  private MvcResult call(Browser browser, String endpoint) throws Exception {
    String[] parts = endpoint.split(" ");
    String path = parts[1].replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
    var request = MockMvcRequestBuilders.request(HttpMethod.valueOf(parts[0]), path)
        .contentType("application/json").content("{}");
    return browser.perform(parts[0].equals("GET") ? request : browser.withCsrf(request));
  }

  @Test
  void visitorsGet401FromCustomerEndpoints() throws Exception {
    List<String> customerEndpoints = new ArrayList<>(CUSTOMER);
    customerEndpoints.addAll(WITH_A_PRODUCT_ID);
    customerEndpoints.addAll(CALLS_WITH_ANOTHER_CUSTOMERS_ID.keySet());
    for (String endpoint : customerEndpoints) {
      assertThat(call(new Browser(mockMvc), endpoint).getResponse().getStatus()).as(endpoint).isEqualTo(401);
    }
  }

  @Test
  void raviGets404WithPriyasIdsAndNothingChanges() throws Exception {
    Browser priya = new Browser(mockMvc);
    priya.login("priya");
    priya.perform(priya.withCsrf(MockMvcRequestBuilders.post("/api/v1/addresses").contentType("application/json")
        .content("""
            {"recipientName":"Priya Sharma","phone":"9876500003","line1":"7 Beach Road","city":"Chennai",
             "state":"TAMIL_NADU","pinCode":"600001"}""")));
    UUID priyasAccount = jdbc.sql("select id from customer.account where contact_email = 'priya@example.com'")
        .query(UUID.class).single();
    TestOrders.TestOrder priyasOrder = TestOrders.create(jdbc, 1_000, priyasAccount);
    UUID priyasNotice = com.shop.shared.Ids.newId();
    jdbc.sql("""
            insert into notification.notification (id, audience, account_id, type, title, body, link, event_key)
            values (:id, 'CUSTOMER', :account, 'ORDER_PLACED', 'Order received', 'x', '/orders/x', :id::text)""")
        .param("id", priyasNotice).param("account", priyasAccount).update();
    String all = "select (select string_agg(id || recipient_name || is_default || updated_at, ',') from customer.address)"
        + " || (select string_agg(id || status::text || updated_at, ',') from orders.customer_order)"
        + " || (select string_agg(id || coalesce(read_at::text, 'unread'), ',') from notification.notification)";
    String before = jdbc.sql(all).query(String.class).single();
    Map<String, String> priyasIds = Map.of(
        "address", jdbc.sql("select id::text from customer.address where recipient_name = 'Priya Sharma'")
            .query(String.class).single(),
        "order", priyasOrder.number(),
        "notification", priyasNotice.toString());

    Browser ravi = new Browser(mockMvc);
    ravi.login("ravi");
    for (var entry : CALLS_WITH_ANOTHER_CUSTOMERS_ID.entrySet()) {
      String[] parts = entry.getKey().split(" ");
      String path = parts[1].replaceAll("\\{[^}]+}", priyasIds.get(entry.getValue()));
      var request = MockMvcRequestBuilders.request(HttpMethod.valueOf(parts[0]), path).contentType("application/json")
          .content("""
              {"recipientName":"Ravi","phone":"9876500001","line1":"x","city":"x","state":"KARNATAKA",
               "pinCode":"560038","isDefault":true}""");
      MvcResult result = ravi.perform(parts[0].equals("GET") ? request : ravi.withCsrf(request));
      assertThat(result.getResponse().getStatus()).as(entry.getKey()).isEqualTo(404);
    }
    String after = jdbc.sql(all).query(String.class).single();
    assertThat(after).isEqualTo(before);
    assertThat(ravi.get("/api/v1/addresses").getResponse().getContentAsString()).doesNotContain("Priya");
    assertThat(ravi.get("/api/v1/orders").getResponse().getContentAsString()).doesNotContain(priyasOrder.number());
    assertThat(ravi.get("/api/v1/notifications").getResponse().getContentAsString()).doesNotContain(priyasNotice.toString());
    jdbc.sql("delete from customer.address").update();
    TestOrders.deleteAll(jdbc);
  }

  @Test
  void adminEndpointsAreClosedToVisitorsAndCustomers() throws Exception {
    Browser ravi = new Browser(mockMvc);
    ravi.login("ravi");
    List<String> admin = new ArrayList<>(endpoints().stream().filter(IsolationTest::isAdmin).toList());
    for (String endpoint : admin) {
      assertThat(call(new Browser(mockMvc), endpoint).getResponse().getStatus()).as("visitor " + endpoint).isEqualTo(401);
      assertThat(call(ravi, endpoint).getResponse().getStatus()).as("customer " + endpoint).isEqualTo(403);
    }
  }
}

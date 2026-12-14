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
 * LLD section 11, isolation test, extended in every step. It reads the list of endpoints from the application and
 * fails if a new one is not covered:
 * <ul>
 *   <li>every /admin endpoint returns 401 for a visitor and 403 for a customer;</li>
 *   <li>every customer endpoint returns 401 for a visitor;</li>
 *   <li>every customer endpoint that takes the ID of an address, order or notification must be listed in
 *       {@link #CALLS_WITH_ANOTHER_CUSTOMERS_ID}, where Ravi calls it with Priya's ID and gets 404 (from session 5).</li>
 * </ul>
 */
@ShopTest
@AutoConfigureMockMvc
class IsolationTest {

  /** Open to everyone (LLD section 8, public). */
  static final Set<String> PUBLIC = Set.of(
      "GET /api/v1/shop-info",
      "GET /api/v1/me",
      "GET /api/v1/auth/google",
      "GET /api/v1/dev/google",
      "POST /api/v1/dev/google");

  /** Customer endpoints without the ID of another record. */
  static final Set<String> CUSTOMER = Set.of(
      "POST /api/v1/auth/logout",
      "POST /api/v1/auth/logout-all");

  /**
   * Customer endpoints with an ID in the path or body: how Ravi calls them with Priya's ID. Each must give 404 and
   * change nothing. Filled from session 5 (addresses), then orders and notifications.
   */
  static final Map<String, String> CALLS_WITH_ANOTHER_CUSTOMERS_ID = Map.of();

  @Autowired MockMvc mvc;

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
          || CALLS_WITH_ANOTHER_CUSTOMERS_ID.containsKey(endpoint);
      if (!covered) {
        uncovered.add(endpoint);
      }
    }
    assertThat(uncovered).as("Endpoints missing from IsolationTest: classify each one").isEmpty();
    assertThat(endpoints()).containsAll(PUBLIC).containsAll(CUSTOMER);
  }

  @Test
  void customerEndpointsWithAnIdAreListedForTheRaviAndPriyaCheck() {
    for (String endpoint : endpoints()) {
      if (!isAdmin(endpoint) && !PUBLIC.contains(endpoint) && endpoint.contains("{")) {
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
    customerEndpoints.addAll(CALLS_WITH_ANOTHER_CUSTOMERS_ID.keySet());
    for (String endpoint : customerEndpoints) {
      assertThat(call(new Browser(mvc), endpoint).getResponse().getStatus()).as(endpoint).isEqualTo(401);
    }
  }

  @Test
  void adminEndpointsAreClosedToVisitorsAndCustomers() throws Exception {
    Browser ravi = new Browser(mvc);
    ravi.login("ravi");
    List<String> admin = new ArrayList<>(endpoints().stream().filter(IsolationTest::isAdmin).toList());
    // Until session 5 adds admin endpoints, check the /admin rule on an address that does not exist yet.
    admin.add("GET /api/v1/admin/customers");
    for (String endpoint : admin) {
      assertThat(call(new Browser(mvc), endpoint).getResponse().getStatus()).as("visitor " + endpoint).isEqualTo(401);
      assertThat(call(ravi, endpoint).getResponse().getStatus()).as("customer " + endpoint).isEqualTo(403);
    }
  }
}

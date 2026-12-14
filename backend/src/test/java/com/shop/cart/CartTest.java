package com.shop.cart;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.inventory.InventoryApi;
import com.shop.inventory.StockLine;
import com.shop.shared.Ids;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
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

@ShopTest
@AutoConfigureMockMvc
class CartTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired InventoryApi inventoryApi;
  @Autowired TransactionTemplate transactionTemplate;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser ravi;
  UUID shirt;
  UUID bottle;

  @BeforeEach
  void twoProductsAndRavi() throws Exception {
    shirt = variant("Shirt", 84_900, 20);
    bottle = variant("Bottle", 59_900, 3);
    ravi = new Browser(mockMvc);
    ravi.login("ravi");
  }

  @AfterEach
  void cleanUp() {
    for (String table : List.of("cart.cart_item", "inventory.stock_reservation", "inventory.stock_level",
        "catalogue.product_image", "catalogue.product_variant", "catalogue.product_option", "catalogue.product")) {
      jdbcClient.sql("delete from " + table).update();
    }
  }

  /** A published product with one variant; the variant gets the ID of the product. */
  private UUID variant(String name, long price, int onHand) {
    UUID id = Ids.newId();
    jdbcClient.sql("""
            insert into catalogue.product (id, name, slug, description, keywords, search_text, mrp_paise, discount_percent,
              price_paise, status, updated_by)
            values (:id, :name, :slug, 'x', '', 'x', 100000, 0, :price, 'PUBLISHED', :id)""")
        .param("id", id).param("name", name).param("slug", id.toString()).param("price", price).update();
    jdbcClient.sql("insert into catalogue.product_variant (id, product_id, active) values (:id, :id, true)")
        .param("id", id).update();
    jdbcClient.sql("insert into inventory.stock_level (variant_id, on_hand, reserved) values (:id, :onHand, 0)")
        .param("id", id).param("onHand", onHand).update();
    return id;
  }

  private MvcResult send(Browser browser, HttpMethod method, String path, Object body) throws Exception {
    var request = MockMvcRequestBuilders.request(method, "/api/v1/cart" + path).contentType("application/json");
    if (body != null) {
      request.content(jsonMapper.writeValueAsString(body));
    }
    return browser.perform(browser.withCsrf(request));
  }

  private MvcResult put(UUID variant, int quantity) throws Exception {
    return send(ravi, HttpMethod.PUT, "/items/" + variant, Map.of("quantity", quantity));
  }

  private MvcResult cart() throws Exception {
    return ravi.get("/api/v1/cart");
  }

  private static Map<String, Object> line(UUID variant, int quantity) {
    return Map.of("variantId", variant.toString(), "quantity", quantity);
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    assertThat(r.getResponse().getStatus()).isEqualTo(200);
    return JsonPath.read(r.getResponse().getContentAsString(), path);
  }

  /** Such as "Shirt 2, Bottle 1 NOT_ENOUGH = 144700 true". */
  private static String text(MvcResult r) throws Exception {
    List<Map<String, Object>> items = at(r, "$.items");
    List<String> parts = new ArrayList<>();
    for (var i : items) {
      parts.add(i.get("name") + " " + i.get("quantity") + (i.get("problem") == null ? "" : " " + i.get("problem")));
    }
    return String.join(", ", parts) + " = " + CartTest.<Object>at(r, "$.itemsTotalPaise") + " " + at(r, "$.canCheckout");
  }

  private UUID raviAccount() {
    return jdbcClient.sql("select id from customer.account where contact_email = 'ravi@example.com'")
        .query(UUID.class).single();
  }

  @Test
  void addsChangesAndRemovesItems() throws Exception {
    assertThat(text(cart())).isEqualTo(" = 0 false");
    assertThat(text(put(shirt, 2))).isEqualTo("Shirt 2 = 169800 true");
    assertThat(text(put(bottle, 1))).isEqualTo("Shirt 2, Bottle 1 = 229700 true");
    assertThat(text(put(shirt, 1))).isEqualTo("Shirt 1, Bottle 1 = 144800 true");
    assertThat(text(send(ravi, HttpMethod.DELETE, "/items/" + shirt, null))).isEqualTo("Bottle 1 = 59900 true");
    assertThat(text(send(ravi, HttpMethod.DELETE, "/items/" + shirt, null))).isEqualTo("Bottle 1 = 59900 true");

    Browser otherDevice = new Browser(mockMvc);
    otherDevice.login("ravi");
    assertThat(text(otherDevice.get("/api/v1/cart"))).isEqualTo("Bottle 1 = 59900 true");
  }

  @Test
  void checksTheLimits() throws Exception {
    assertThat(put(shirt, 0).getResponse().getStatus()).isEqualTo(422);
    assertThat(put(shirt, 11).getResponse().getStatus()).isEqualTo(422);
    assertThat(put(UUID.randomUUID(), 1).getResponse().getStatus()).isEqualTo(404);
    for (int i = 0; i < 49; i++) {
      put(variant("P" + i, 100, 1), 1);
    }
    put(shirt, 1);
    assertThat(put(bottle, 1).getResponse().getStatus()).isEqualTo(422); // the 51st item
    assertThat(put(shirt, 3).getResponse().getStatus()).isEqualTo(200); // a change is fine
  }

  @Test
  void twoTabsCannotPassTheLimitTogether() throws Exception {
    for (int i = 0; i < 48; i++) {
      put(variant("P" + i, 100, 1), 1);
    }
    try (var pool = Executors.newFixedThreadPool(6)) {
      List<Callable<MvcResult>> calls = new ArrayList<>();
      for (int i = 0; i < 6; i++) {
        UUID extra = variant("Extra" + i, 100, 1);
        calls.add(() -> put(extra, 1));
      }
      for (var call : pool.invokeAll(calls)) {
        call.get();
      }
    }
    assertThat(CartTest.<List<?>>at(cart(), "$.items")).hasSize(50);
  }

  @Test
  void aChangedPriceAppearsAtOnce() throws Exception {
    put(shirt, 2);
    jdbcClient.sql("update catalogue.product set price_paise = 79900 where id = :id").param("id", shirt).update();
    assertThat(text(cart())).isEqualTo("Shirt 2 = 159800 true");
  }

  @Test
  void showsProblemsWithoutDeletingItems() throws Exception {
    UUID archived = variant("Archived", 100, 5);
    UUID switchedOff = variant("Switched off", 100, 5);
    UUID gone = variant("Gone", 100, 5);
    put(shirt, 2);
    put(bottle, 4);
    put(archived, 1);
    put(switchedOff, 1);
    put(gone, 1);
    jdbcClient.sql("update catalogue.product set status = 'ARCHIVED' where id = :id").param("id", archived).update();
    jdbcClient.sql("update catalogue.product_variant set active = false where id = :id").param("id", switchedOff).update();
    jdbcClient.sql("update inventory.stock_level set reserved = 5 where variant_id = :id").param("id", gone).update();

    MvcResult cart = cart();
    assertThat(text(cart)).isEqualTo("Shirt 2, Bottle 4 NOT_ENOUGH, Archived 1 NOT_SOLD, Switched off 1 NOT_SOLD,"
        + " Gone 1 OUT_OF_STOCK = 409400 false");
    assertThat(CartTest.<List<Integer>>at(cart, "$.items[*].maxQuantity")).containsExactly(10, 3, 0, 0, 0);
  }

  @Test
  void ownUnpaidOrderDoesNotBlockTheCustomer() throws Exception {
    put(bottle, 3);
    UUID unpaid = transactionTemplate.execute(tx ->
        inventoryApi.reserve(Ids.newId(), raviAccount(), List.of(new StockLine(bottle, 3))));
    assertThat(text(cart())).isEqualTo("Bottle 3 = 179700 true");

    Browser priya = new Browser(mockMvc);
    priya.login("priya");
    assertThat(text(send(priya, HttpMethod.PUT, "/items/" + bottle, Map.of("quantity", 1))))
        .isEqualTo("Bottle 1 OUT_OF_STOCK = 0 false");
    transactionTemplate.executeWithoutResult(tx -> inventoryApi.confirm(unpaid));
    assertThat(text(cart())).isEqualTo("Bottle 3 OUT_OF_STOCK = 0 false");
  }

  @Test
  void mergesTheVisitorsCartAndTwiceGivesTheSame() throws Exception {
    put(shirt, 2);
    UUID cap = variant("Cap", 100, 50);
    List<?> visitor = List.of(line(cap, 4), line(shirt, 1), line(bottle, 2), line(UUID.randomUUID(), 1));
    String merged = "Shirt 2, Cap 4, Bottle 2 = 290000 true";
    assertThat(text(send(ravi, HttpMethod.POST, "/merge", visitor))).isEqualTo(merged);
    assertThat(text(send(ravi, HttpMethod.POST, "/merge", visitor))).isEqualTo(merged);
    assertThat(text(send(ravi, HttpMethod.POST, "/merge", List.of(line(shirt, 5))))).startsWith("Shirt 5, Cap 4");
    assertThat(text(send(ravi, HttpMethod.POST, "/merge", List.of()))).startsWith("Shirt 5, Cap 4");
  }

  @Test
  void mergeIgnoresWhatDoesNotFit() throws Exception {
    put(shirt, 1);
    List<Map<String, Object>> visitor = new ArrayList<>();
    visitor.add(line(shirt, 99));
    visitor.add(line(bottle, 0));
    visitor.add(line(bottle, -5));
    for (int i = 0; i < 55; i++) {
      visitor.add(line(variant("P" + i, 100, 1), 1));
    }
    MvcResult merged = send(ravi, HttpMethod.POST, "/merge", visitor);
    assertThat(CartTest.<List<?>>at(merged, "$.items")).hasSize(50);
    assertThat(CartTest.<Integer>at(merged, "$.items[0].quantity")).isEqualTo(10);
    assertThat(CartTest.<List<String>>at(merged, "$.items[*].name")).doesNotContain("Bottle").contains("P0").doesNotContain("P54");
    assertThat(send(ravi, HttpMethod.POST, "/merge", Collections.singletonList(null)).getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  void visitorsSeeTheirCartAndNothingIsSaved() throws Exception {
    Browser visitor = new Browser(mockMvc);
    MvcResult preview = send(visitor, HttpMethod.POST, "/preview",
        List.of(line(bottle, 5), line(UUID.randomUUID(), 1), line(shirt, 1)));
    assertThat(text(preview)).isEqualTo("Bottle 5 NOT_ENOUGH, Shirt 1 = 384400 false");
    assertThat(jdbcClient.sql("select count(*) from cart.cart_item").query(Long.class).single()).isZero();
    assertThat(visitor.get("/api/v1/cart").getResponse().getStatus()).isEqualTo(401);
  }

  @Test
  void theItemShowsThePhotoOfItsColour() throws Exception {
    UUID navy = Ids.newId();
    jdbcClient.sql("insert into catalogue.product_option (id, product_id, kind, value, sort_order) values (:id, :p, 'COLOUR', 'Navy', 0)")
        .param("id", navy).param("p", shirt).update();
    jdbcClient.sql("update catalogue.product_variant set colour_id = :navy where id = :id")
        .param("navy", navy).param("id", shirt).update();
    photo("first", null, 0);
    put(shirt, 1);
    assertThat(CartTest.<String>at(cart(), "$.items[0].image.baseUrl")).endsWith("/first");
    photo("navy", navy, 1);
    MvcResult cart = cart();
    assertThat(CartTest.<String>at(cart, "$.items[0].image.baseUrl")).endsWith("/navy");
    assertThat(CartTest.<String>at(cart, "$.items[0].colour")).isEqualTo("Navy");
  }

  private void photo(String key, UUID colour, int order) {
    jdbcClient.sql("""
            insert into catalogue.product_image (id, product_id, colour_id, storage_key, alt_text, width, height, sort_order)
            values (:id, :product, cast(:colour as uuid), :key, 'x', 8, 10, :order)""")
        .param("id", Ids.newId()).param("product", shirt).param("colour", colour == null ? null : colour.toString())
        .param("key", key).param("order", order).update();
  }

  @Test
  void raviCannotSeeOrChangePriyasCart() throws Exception {
    Browser priya = new Browser(mockMvc);
    priya.login("priya");
    send(priya, HttpMethod.PUT, "/items/" + shirt, Map.of("quantity", 7));
    assertThat(text(cart())).isEqualTo(" = 0 false");
    put(shirt, 1);
    send(ravi, HttpMethod.POST, "/merge", List.of(line(shirt, 10)));
    send(ravi, HttpMethod.DELETE, "/items/" + shirt, null);
    assertThat(text(priya.get("/api/v1/cart"))).startsWith("Shirt 7 =");
  }
}

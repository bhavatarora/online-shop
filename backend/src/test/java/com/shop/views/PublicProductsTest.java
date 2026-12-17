package com.shop.views;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.jayway.jsonpath.JsonPath;
import com.shop.ShopTest;
import com.shop.catalogue.SearchText;
import com.shop.shared.Ids;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** All requests are sent without login. */
@ShopTest
@AutoConfigureMockMvc
class PublicProductsTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;

  int minutes;

  @AfterEach
  void cleanUp() {
    jdbcClient.sql("delete from inventory.stock_level").update();
    jdbcClient.sql("delete from catalogue.product_image").update();
    jdbcClient.sql("delete from catalogue.product_variant").update();
    jdbcClient.sql("delete from catalogue.product_option").update();
    jdbcClient.sql("delete from catalogue.product").update();
  }

  /** Each product is published one minute after the one before. */
  private UUID product(String name, String status, long price, Integer featured) {
    UUID id = Ids.newId();
    jdbcClient.sql("""
            insert into catalogue.product (id, name, slug, description, keywords, search_text, mrp_paise, discount_percent,
              price_paise, status, featured_rank, first_published_at, updated_by)
            values (:id, :name, :slug, 'Good', '', :search, :price, 0, :price, cast(:status as catalogue.product_status),
              cast(:featured as smallint), timestamptz '2026-01-01 00:00Z' + :minutes * interval '1 minute', :id)""")
        .param("id", id).param("name", name).param("slug", name.toLowerCase().replaceAll("[^a-z0-9]+", "-"))
        .param("search", SearchText.forProduct(name, "", List.of())).param("price", price).param("status", status)
        .param("featured", featured).param("minutes", minutes++).update();
    return id;
  }

  private UUID published(String name) {
    return product(name, "PUBLISHED", 50_000, null);
  }

  private UUID option(UUID product, String kind, String value, int order) {
    UUID id = Ids.newId();
    jdbcClient.sql("""
            insert into catalogue.product_option (id, product_id, kind, value, sort_order)
            values (:id, :product, cast(:kind as catalogue.option_kind), :value, :order)""")
        .param("id", id).param("product", product).param("kind", kind).param("value", value).param("order", order).update();
    return id;
  }

  private UUID variant(UUID product, UUID size, boolean active, int onHand, int reserved) {
    UUID id = Ids.newId();
    jdbcClient.sql("insert into catalogue.product_variant (id, product_id, size_id, active) values (:id, :product, cast(:size as uuid), :active)")
        .param("id", id).param("product", product).param("size", size == null ? null : size.toString())
        .param("active", active).update();
    jdbcClient.sql("insert into inventory.stock_level (variant_id, on_hand, reserved) values (:id, :onHand, :reserved)")
        .param("id", id).param("onHand", onHand).param("reserved", reserved).update();
    return id;
  }

  private void photo(UUID product, String key, int order) {
    jdbcClient.sql("""
            insert into catalogue.product_image (id, product_id, storage_key, alt_text, width, height, sort_order)
            values (:id, :product, :key, :key, 800, 1000, :order)""")
        .param("id", Ids.newId()).param("product", product).param("key", key).param("order", order).update();
  }

  private MvcResult get(String path, String... params) throws Exception {
    MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get("/api/v1" + path);
    for (int i = 0; i < params.length; i += 2) {
      request.param(params[i], params[i + 1]);
    }
    return mockMvc.perform(request).andReturn();
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    assertThat(r.getResponse().getStatus()).isEqualTo(200);
    return JsonPath.read(r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8), path);
  }

  private List<String> search(String q) throws Exception {
    return at(get("/products", "q", q), "$.items[*].name");
  }

  @Test
  void shirtFindsMensAndWomensAndShirtForMenOnlyMens() throws Exception {
    published("Cotton shirt for men");
    published("Linen shirt for women");
    published("Water bottle");
    assertThat(search("shirt")).containsExactly("Linen shirt for women", "Cotton shirt for men");
    assertThat(search("SHIRTS")).hasSize(2);
    assertThat(search("shirt for men")).containsExactly("Cotton shirt for men");
    assertThat(search("women's shirt")).containsExactly("Linen shirt for women");
    assertThat(search("shirt bottle")).isEmpty();
    assertThat(search(" ")).hasSize(3);
  }

  @Test
  void specialCharactersAreHarmless() throws Exception {
    published("100% cotton_shirt");
    published("Bottle");
    for (String q : List.of("%", "_", "\\", "'", "%%%", "\\\\\\")) {
      assertThat(search(q)).as(q).hasSize(2); // nothing left to search for means all products
    }
    assertThat(search("cot%n")).isEmpty();
    assertThat(search("cott_n")).isEmpty();
    assertThat(search("'; drop table catalogue.product; --")).isEmpty();
    assertThat(search("bottle' or '1'='1")).isEmpty();
    assertThat(search("cotton%shirt")).containsExactly("100% cotton_shirt");
    assertThat(search("x".repeat(5_000))).isEmpty();
  }

  @Test
  void onlyPublishedProductsAreVisible() throws Exception {
    product("Draft shirt", "DRAFT", 100, 1);
    product("Archived shirt", "ARCHIVED", 100, 2);
    product("Real shirt", "PUBLISHED", 100, 3);
    assertThat(search("shirt")).containsExactly("Real shirt");
    MvcResult home = get("/home");
    assertThat(PublicProductsTest.<List<String>>at(home, "$.featured[*].name")).containsExactly("Real shirt");
    assertThat(PublicProductsTest.<List<String>>at(home, "$.newest[*].name")).containsExactly("Real shirt");
    for (String slug : List.of("draft-shirt", "archived-shirt", "no-such-shirt")) {
      assertThat(get("/products/" + slug).getResponse().getStatus()).as(slug).isEqualTo(404);
    }
    assertThat(get("/products/real-shirt").getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  void sortsAndPagesInAStableOrder() throws Exception {
    product("A", "PUBLISHED", 300, null);
    product("B", "PUBLISHED", 100, null);
    product("C", "PUBLISHED", 200, null);
    product("D", "PUBLISHED", 200, null);
    assertThat(PublicProductsTest.<List<String>>at(get("/products"), "$.items[*].name")).containsExactly("D", "C", "B", "A");
    assertThat(PublicProductsTest.<List<String>>at(get("/products", "sort", "price_asc"), "$.items[*].name"))
        .containsExactly("B", "C", "D", "A");
    assertThat(PublicProductsTest.<List<String>>at(get("/products", "sort", "price_desc"), "$.items[*].name"))
        .containsExactly("A", "D", "C", "B");
    MvcResult second = get("/products", "sort", "price_asc", "size", "3", "page", "2");
    assertThat(PublicProductsTest.<List<String>>at(second, "$.items[*].name")).containsExactly("A");
    assertThat(PublicProductsTest.<Integer>at(second, "$.totalItems")).isEqualTo(4);
    assertThat(PublicProductsTest.<Integer>at(second, "$.totalPages")).isEqualTo(2);
    assertThat(get("/products", "size", "49").getResponse().getStatus()).isEqualTo(400);
    assertThat(get("/products", "sort", "name").getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  void homeShowsFeaturedByPositionAndAtMost12Newest() throws Exception {
    for (int i = 1; i <= 14; i++) {
      product("P" + i, "PUBLISHED", 100, i == 3 ? Integer.valueOf(2) : i == 5 ? Integer.valueOf(1) : null);
    }
    MvcResult home = get("/home");
    assertThat(PublicProductsTest.<List<String>>at(home, "$.featured[*].name")).containsExactly("P5", "P3");
    assertThat(PublicProductsTest.<List<String>>at(home, "$.newest[*].name")).hasSize(12).startsWith("P14", "P13");
  }

  @Test
  void inStockMeansThatAVariantOnSaleIsAvailable() throws Exception {
    variant(published("Available"), null, true, 5, 4);
    variant(published("All reserved"), null, true, 5, 5);
    variant(published("Switched off"), null, false, 5, 0);
    published("No stock row");
    assertThat(PublicProductsTest.<List<String>>at(get("/products", "inStock", "true"), "$.items[*].name"))
        .containsExactly("Available");
    assertThat(PublicProductsTest.<List<Boolean>>at(get("/products"), "$.items[*].inStock"))
        .containsExactly(false, false, false, true);
  }

  @Test
  void productDetailsShowOnlyWhatIsOnSaleAndMarkSoldOut() throws Exception {
    UUID shirt = published("Shirt");
    UUID large = option(shirt, "SIZE", "L", 1);
    UUID small = option(shirt, "SIZE", "S", 0);
    UUID huge = option(shirt, "SIZE", "XXL", 2);
    UUID inStock = variant(shirt, small, true, 1, 0);
    UUID soldOut = variant(shirt, large, true, 2, 2);
    variant(shirt, huge, false, 9, 0);
    photo(shirt, "products/x/second", 1);
    photo(shirt, "products/x/first", 0);

    MvcResult details = get("/products/shirt");
    assertThat(PublicProductsTest.<List<String>>at(details, "$.sizes[*].value")).containsExactly("S", "L");
    assertThat(PublicProductsTest.<List<String>>at(details, "$.variants[?(@.inStock == true)].id"))
        .containsExactly(inStock.toString());
    assertThat(PublicProductsTest.<List<String>>at(details, "$.variants[?(@.inStock == false)].id"))
        .containsExactly(soldOut.toString());
    assertThat(PublicProductsTest.<List<String>>at(details, "$.images[*].baseUrl"))
        .containsExactly("/api/v1/media/products/x/first", "/api/v1/media/products/x/second");
    assertThat(PublicProductsTest.<String>at(get("/products"), "$.items[0].image.baseUrl"))
        .isEqualTo("/api/v1/media/products/x/first");
    // Visitors, and so competitors, do not learn the real stock.
    assertThat(details.getResponse().getContentAsString()).doesNotContainIgnoringCase("onHand").doesNotContain("sku");
  }

  @Test
  void aCustomerMayBuyWhatIsAvailableButAtMost10() throws Exception {
    UUID shirt = published("Shirt");
    variant(shirt, option(shirt, "SIZE", "S", 0), true, 5, 2);
    variant(shirt, option(shirt, "SIZE", "M", 1), true, 500, 0);
    variant(shirt, option(shirt, "SIZE", "L", 2), true, 3, 4);
    assertThat(PublicProductsTest.<List<Integer>>at(get("/products/shirt"), "$.variants[*].maxQuantity"))
        .containsExactly(3, 10, 0);
  }

  @Test
  void theNumberOfQueriesDoesNotGrowWithThePageSize() throws Exception {
    for (int i = 0; i < 30; i++) {
      UUID p = published("Shirt " + i);
      variant(p, null, true, 1, 0);
      photo(p, "products/" + i, 0);
    }
    int small = queriesFor("2");
    assertThat(small).isBetween(1, 3);
    assertThat(queriesFor("30")).isEqualTo(small);
  }

  private int queriesFor(String size) throws Exception {
    Logger logger = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    Level before = logger.getLevel();
    logger.setLevel(Level.DEBUG);
    logger.addAppender(appender);
    try {
      assertThat(PublicProductsTest.<List<?>>at(get("/products", "q", "shirt", "inStock", "true", "size", size), "$.items"))
          .hasSize(Integer.parseInt(size));
    } finally {
      logger.detachAppender(appender);
      logger.setLevel(before);
    }
    return (int) appender.list.stream().filter(e -> e.getFormattedMessage().startsWith("Executing prepared SQL statement")).count();
  }

  @Test
  void theSitemapListsEveryPublishedProductAndNothingElse() throws Exception {
    published("Linen shirt");
    product("Draft cap", "DRAFT", 10_000, null);
    product("Old bottle", "ARCHIVED", 10_000, null);
    published("Steel bottle");
    MvcResult urls = get("/product-urls");
    assertThat(PublicProductsTest.<List<String>>at(urls, "$.items[*].slug")).containsExactly("linen-shirt", "steel-bottle");
    assertThat(PublicProductsTest.<Integer>at(urls, "$.size")).isEqualTo(1000);
    assertThat(PublicProductsTest.<List<String>>at(urls, "$.items[*].updatedAt")).allMatch(t -> t.endsWith("Z"));
  }
}

package com.shop.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import java.util.List;
import java.util.Map;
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

/** Products from the admin form: price, sizes, colours, variants, versions, SKUs, page addresses and search. */
@ShopTest
@AutoConfigureMockMvc
class AdminProductsTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser admin;

  @BeforeEach
  void logIn() throws Exception {
    admin = new Browser(mockMvc);
    admin.login("admin");
  }

  @AfterEach
  void cleanUp() {
    jdbcClient.sql("delete from catalogue.product_variant").update();
    jdbcClient.sql("delete from catalogue.product_option").update();
    jdbcClient.sql("delete from catalogue.product").update();
  }

  private MvcResult send(HttpMethod method, String path, Object body) throws Exception {
    var request = MockMvcRequestBuilders.request(method, path).contentType("application/json")
        .content(body == null ? "" : jsonMapper.writeValueAsString(body));
    return admin.perform(method == HttpMethod.GET ? request : admin.withCsrf(request));
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> json(MvcResult r) throws Exception {
    return jsonMapper.readValue(r.getResponse().getContentAsString(), Map.class);
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(), path);
  }

  private static Map<String, Object> option(String value) {
    return Map.of("value", value);
  }

  private static Map<String, Object> variant(String size, String colour, String sku) {
    var v = new java.util.HashMap<String, Object>();
    v.put("size", size);
    v.put("colour", colour);
    v.put("sku", sku);
    v.put("active", true);
    return v;
  }

  private static Map<String, Object> product(String name, long mrp, int discount, List<?> sizes, List<?> colours,
      List<?> variants) {
    var p = new java.util.HashMap<String, Object>();
    p.put("name", name);
    p.put("description", "A good " + name.toLowerCase());
    p.put("keywords", "clothes, clothing");
    p.put("mrpPaise", mrp);
    p.put("discountPercent", discount);
    p.put("sizes", sizes);
    p.put("colours", colours);
    p.put("variants", variants);
    return p;
  }

  private MvcResult shirt() throws Exception {
    return send(HttpMethod.POST, "/api/v1/admin/products", product("Classic cotton shirt for men", 99_900, 15,
        List.of(option("S"), option("M")), List.of(option("White"), option("Sky blue")),
        List.of(variant("S", "White", "SH-9031"), variant("S", "Sky blue", null), variant("M", "White", null),
            variant("M", "Sky blue", null))));
  }

  @Test
  void createsAShirtWithSizesAndColoursAtTheRightPrice() throws Exception {
    MvcResult created = shirt();
    assertThat(created.getResponse().getStatus()).isEqualTo(201);
    assertThat(at(created, "$.pricePaise").toString()).isEqualTo("84900");
    assertThat(at(created, "$.status").toString()).isEqualTo("DRAFT");
    assertThat(at(created, "$.slug").toString()).isEqualTo("classic-cotton-shirt-for-men");
    assertThat((List<String>) at(created, "$.sizes[*].value")).containsExactly("S", "M");
    assertThat((List<?>) at(created, "$.variants")).hasSize(4);
    assertThat(at(created, "$.version").toString()).isEqualTo("0");
    String searchText = jdbcClient.sql("select search_text from catalogue.product").query(String.class).single();
    assertThat(searchText).isEqualTo(" classic cotton shirt for men clothes clothing white sky blue");
  }

  @Test
  void createsABottleWithSizesOnlyAndAGiftBoxWithNeither() throws Exception {
    MvcResult bottle = send(HttpMethod.POST, "/api/v1/admin/products", product("Steel water bottle", 59_900, 0,
        List.of(option("500 ml"), option("1 litre")), List.of(),
        List.of(variant("500 ml", null, null), variant("1 litre", null, null))));
    assertThat(bottle.getResponse().getStatus()).isEqualTo(201);
    assertThat(at(bottle, "$.pricePaise").toString()).isEqualTo("59900");

    MvcResult giftBox = send(HttpMethod.POST, "/api/v1/admin/products",
        product("Festive gift box", 149_900, 0, List.of(), List.of(), List.of()));
    assertThat(giftBox.getResponse().getStatus()).isEqualTo(201);
    assertThat((List<?>) at(giftBox, "$.variants")).hasSize(1);
    assertThat((Boolean) at(giftBox, "$.variants[0].active")).isTrue();
  }

  @Test
  void checksTheFields() throws Exception {
    MvcResult bad = send(HttpMethod.POST, "/api/v1/admin/products", product(" ", 50, 95,
        List.of(option("M"), option("m")), List.of(), List.of(variant("XL", null, null))));
    assertThat(bad.getResponse().getStatus()).isEqualTo(422);
    List<String> fields = at(bad, "$.fieldErrors[*].field");
    assertThat(fields).contains("name", "mrpPaise", "sizes[1].value", "variants[0].size");

    MvcResult belowOneRupee = send(HttpMethod.POST, "/api/v1/admin/products",
        product("Sticker", 100, 50, List.of(), List.of(), List.of()));
    assertThat((List<String>) at(belowOneRupee, "$.fieldErrors[*].field")).containsExactly("discountPercent");

    MvcResult noSize = send(HttpMethod.POST, "/api/v1/admin/products", product("Kurta", 109_900, 25,
        List.of(option("M")), List.of(), List.of(variant(null, null, null))));
    assertThat(at(noSize, "$.fieldErrors[0].message").toString()).contains("needs a size");
  }

  @Test
  void savedVariantsStayAndCannotSwitchOptions() throws Exception {
    Map<String, Object> saved = json(shirt());
    String id = saved.get("id").toString();
    List<Map<String, Object>> variants = (List<Map<String, Object>>) saved.get("variants");

    // Leaving out a saved variant is refused.
    Map<String, Object> withoutOne = new java.util.HashMap<>(saved);
    withoutOne.put("variants", variants.subList(1, variants.size()));
    assertThat(at(send(HttpMethod.PUT, "/api/v1/admin/products/" + id, withoutOne), "$.fieldErrors[0].message")
        .toString()).contains("Every saved variant must be sent");

    // A saved variant cannot move to another size.
    Map<String, Object> switched = new java.util.HashMap<>(saved);
    List<Map<String, Object>> changed = new java.util.ArrayList<>();
    for (Map<String, Object> v : variants) {
      changed.add(new java.util.HashMap<>(v));
    }
    changed.get(0).put("size", "M");
    changed.get(2).put("size", "S");
    switched.put("variants", changed);
    assertThat(send(HttpMethod.PUT, "/api/v1/admin/products/" + id, switched).getResponse().getStatus())
        .isEqualTo(422);

    // Removing a size that a saved variant uses is refused; switching the variant off is the way.
    Map<String, Object> noM = new java.util.HashMap<>(saved);
    noM.put("sizes", List.of(((List<?>) saved.get("sizes")).get(0)));
    MvcResult inUse = send(HttpMethod.PUT, "/api/v1/admin/products/" + id, noM);
    assertThat(inUse.getResponse().getStatus()).isEqualTo(422);
    assertThat(at(inUse, "$.fieldErrors[*].message").toString()).contains("used by a saved variant");
  }

  @Test
  void addsASizeAndRenamesAColourKeepingTheVariants() throws Exception {
    Map<String, Object> saved = json(shirt());
    String id = saved.get("id").toString();
    Map<String, Object> next = new java.util.HashMap<>(saved);
    List<Object> sizes = new java.util.ArrayList<>((List<?>) saved.get("sizes"));
    sizes.add(option("L"));
    next.put("sizes", sizes);
    List<Map<String, Object>> colours = new java.util.ArrayList<>();
    for (Object c : (List<?>) saved.get("colours")) {
      Map<String, Object> copy = new java.util.HashMap<>((Map<String, Object>) c);
      if (copy.get("value").equals("Sky blue")) {
        copy.put("value", "Light blue");
      }
      colours.add(copy);
    }
    next.put("colours", colours);
    List<Object> variants = new java.util.ArrayList<>();
    for (Object v : (List<?>) saved.get("variants")) {
      Map<String, Object> copy = new java.util.HashMap<>((Map<String, Object>) v);
      if ("Sky blue".equals(copy.get("colour"))) {
        copy.put("colour", "Light blue");
      }
      variants.add(copy);
    }
    variants.add(variant("L", "White", null));
    next.put("variants", variants);

    MvcResult updated = send(HttpMethod.PUT, "/api/v1/admin/products/" + id, next);
    assertThat(updated.getResponse().getStatus()).isEqualTo(200);
    assertThat((List<?>) at(updated, "$.variants")).hasSize(5);
    assertThat((List<String>) at(updated, "$.colours[*].value")).containsExactly("White", "Light blue");
    assertThat(at(updated, "$.version").toString()).isEqualTo("1");
  }

  @Test
  void twoAdminsEditingTheSameProductTheSecondGetsAConflict() throws Exception {
    Map<String, Object> saved = json(shirt());
    String id = saved.get("id").toString();
    Browser otherAdmin = new Browser(mockMvc);
    otherAdmin.login("admin");

    Map<String, Object> first = new java.util.HashMap<>(saved);
    first.put("discountPercent", 20);
    assertThat(send(HttpMethod.PUT, "/api/v1/admin/products/" + id, first).getResponse().getStatus()).isEqualTo(200);

    Map<String, Object> second = new java.util.HashMap<>(saved); // still version 0
    second.put("name", "Shirt renamed");
    MvcResult conflict = otherAdmin.perform(otherAdmin.withCsrf(MockMvcRequestBuilders.put("/api/v1/admin/products/" + id)
        .contentType("application/json").content(jsonMapper.writeValueAsString(second))));
    assertThat(conflict.getResponse().getStatus()).isEqualTo(409);
    assertThat(at(conflict, "$.code").toString()).isEqualTo("VERSION_CONFLICT");
    assertThat(jdbcClient.sql("select name from catalogue.product").query(String.class).single())
        .isEqualTo("Classic cotton shirt for men");
  }

  @Test
  void aSkuCanBeUsedOnlyOnce() throws Exception {
    shirt();
    MvcResult second = send(HttpMethod.POST, "/api/v1/admin/products", product("Another shirt", 50_000, 0,
        List.of(), List.of(), List.of(variant(null, null, "SH-9031"))));
    assertThat(second.getResponse().getStatus()).isEqualTo(409);
    assertThat(at(second, "$.code").toString()).isEqualTo("SKU_ALREADY_USED");
  }

  @Test
  void pageAddressesAreUnique() throws Exception {
    shirt();
    MvcResult again = send(HttpMethod.POST, "/api/v1/admin/products", product("Classic Cotton Shirt for Men!", 99_900, 0,
        List.of(), List.of(), List.of()));
    assertThat(at(again, "$.slug").toString()).isEqualTo("classic-cotton-shirt-for-men-2");
    MvcResult hindi = send(HttpMethod.POST, "/api/v1/admin/products",
        product("सूती कुर्ता", 99_900, 0, List.of(), List.of(), List.of()));
    assertThat(at(hindi, "$.slug").toString()).matches("product-[0-9a-f]{12}");
  }

  @Test
  void searchesByWordsOrSku() throws Exception {
    shirt();
    send(HttpMethod.POST, "/api/v1/admin/products", product("Linen shirt for women", 129_900, 10,
        List.of(), List.of(), List.of()));
    List<String> men = at(admin.perform(MockMvcRequestBuilders.get("/api/v1/admin/products").param("q", "shirt for men")),
        "$.items[*].name");
    assertThat(men).containsExactly("Classic cotton shirt for men");
    List<String> shirts = at(admin.perform(MockMvcRequestBuilders.get("/api/v1/admin/products").param("q", "shirts")),
        "$.items[*].name");
    assertThat(shirts).containsExactlyInAnyOrder("Classic cotton shirt for men", "Linen shirt for women");
    List<String> bySku = at(admin.perform(MockMvcRequestBuilders.get("/api/v1/admin/products").param("q", "9031")),
        "$.items[*].name");
    assertThat(bySku).containsExactly("Classic cotton shirt for men");
    List<String> drafts = at(admin.get("/api/v1/admin/products?status=PUBLISHED"), "$.items[*].name");
    assertThat(drafts).isEmpty();
  }

  @Test
  void pricePreviewUsesTheSameRule() throws Exception {
    assertThat(at(admin.get("/api/v1/admin/price-preview?mrpPaise=99900&discountPercent=15"), "$.pricePaise").toString())
        .isEqualTo("84900");
    assertThat(admin.get("/api/v1/admin/price-preview?mrpPaise=99900&discountPercent=95").getResponse().getStatus())
        .isEqualTo(422);
  }
}

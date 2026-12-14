package com.shop.views;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.inventory.InventoryApi;
import com.shop.inventory.StockLine;
import com.shop.inventory.VariantBackInStock;
import java.util.ArrayList;
import java.util.HashMap;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@ShopTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class AdminStockTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired InventoryApi inventoryApi;
  @Autowired TransactionTemplate transactionTemplate;
  @Autowired ApplicationEvents applicationEvents;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser admin;
  String small;
  String medium;

  @BeforeEach
  void createAShirtInTwoSizes() throws Exception {
    admin = new Browser(mockMvc);
    admin.login("admin");
    MvcResult shirt = create("Cotton shirt for men", List.of("S", "M"), "TX9-");
    List<String> ids = at(shirt, "$.variants[*].id");
    small = ids.get(0);
    medium = ids.get(1);
  }

  @AfterEach
  void cleanUp() {
    jdbcClient.sql("delete from notification.stock_alert").update();
    jdbcClient.sql("delete from inventory.stock_movement").update();
    jdbcClient.sql("delete from inventory.stock_reservation").update();
    jdbcClient.sql("delete from inventory.stock_level").update();
    jdbcClient.sql("delete from catalogue.product_variant").update();
    jdbcClient.sql("delete from catalogue.product_option").update();
    jdbcClient.sql("delete from catalogue.product").update();
  }

  private MvcResult create(String name, List<String> sizes, String skuStart) throws Exception {
    return admin.perform(admin.withCsrf(MockMvcRequestBuilders.post("/api/v1/admin/products")
        .contentType("application/json").content(jsonMapper.writeValueAsString(Map.of(
            "name", name, "description", "Good", "keywords", "", "mrpPaise", 99_900, "discountPercent", 0,
            "sizes", sizes.stream().map(s -> Map.of("value", s)).toList(), "colours", List.of(),
            "variants", sizes.stream().map(s -> Map.of("size", s, "sku", skuStart + s, "active", true)).toList())))));
  }

  private MvcResult enter(String variant, UUID key, String type, Integer quantity, Integer expected, String note)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("type", type);
    body.put("quantity", quantity);
    body.put("expectedOnHand", expected);
    body.put("note", note);
    var request = MockMvcRequestBuilders.post("/api/v1/admin/stock/" + variant + "/entries")
        .contentType("application/json").content(jsonMapper.writeValueAsString(body));
    if (key != null) {
      request.header("Idempotency-Key", key.toString());
    }
    return admin.perform(admin.withCsrf(request));
  }

  private MvcResult receive(String variant, int quantity) throws Exception {
    return enter(variant, UUID.randomUUID(), "RECEIVED", quantity, null, null);
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(), path);
  }

  private static void assertNumbers(MvcResult r, int onHand, int reserved, int available) throws Exception {
    assertThat(r.getResponse().getStatus()).isEqualTo(201);
    assertThat(List.of(AdminStockTest.<Integer>at(r, "$.onHand"), AdminStockTest.<Integer>at(r, "$.reserved"),
        AdminStockTest.<Integer>at(r, "$.available"))).containsExactly(onHand, reserved, available);
  }

  private static void assertError(MvcResult r, int status, String code) throws Exception {
    assertThat(r.getResponse().getStatus()).isEqualTo(status);
    assertThat(AdminStockTest.<String>at(r, "$.code")).isEqualTo(code);
  }

  private UUID reserve(String variant, int quantity) {
    return transactionTemplate.execute(tx -> inventoryApi.reserve(UUID.randomUUID(), null,
        List.of(new StockLine(UUID.fromString(variant), quantity))));
  }

  private MvcResult list(String query) throws Exception {
    return admin.get("/api/v1/admin/stock" + query);
  }

  @Test
  void add20Mark2DamagedAndSee18WithTheHistory() throws Exception {
    assertNumbers(receive(small, 20), 20, 0, 20);
    assertNumbers(enter(small, UUID.randomUUID(), "DAMAGED", 2, null, " Torn in the box "), 18, 0, 18);
    assertNumbers(enter(small, UUID.randomUUID(), "COUNTED", 17, 18, "One missing"), 17, 0, 17);
    assertNumbers(enter(small, UUID.randomUUID(), "COUNTED", 17, 17, "Counted again"), 17, 0, 17);

    MvcResult history = admin.get("/api/v1/admin/stock/" + small + "/movements");
    assertThat(AdminStockTest.<List<String>>at(history, "$.items[*].type"))
        .containsExactly("COUNTED", "COUNTED", "DAMAGED", "RECEIVED");
    assertThat(AdminStockTest.<List<Integer>>at(history, "$.items[*].change")).containsExactly(0, -1, -2, 20);
    assertThat(AdminStockTest.<List<Integer>>at(history, "$.items[*].onHandAfter")).containsExactly(17, 17, 18, 20);
    assertThat(AdminStockTest.<String>at(history, "$.items[2].note")).isEqualTo("Torn in the box");
    assertThat(AdminStockTest.<String>at(history, "$.items[0].actorName")).isEqualTo("Admin");
  }

  @Test
  void aRepeatedEntryChangesTheStockOnce() throws Exception {
    UUID key = UUID.randomUUID();
    assertNumbers(enter(small, key, "RECEIVED", 20, null, null), 20, 0, 20);
    assertNumbers(enter(small, key, "RECEIVED", 20, null, null), 20, 0, 20);
    assertError(enter(small, key, "RECEIVED", 21, null, null), 409, "KEY_REUSED");
    assertError(enter(medium, key, "RECEIVED", 20, null, null), 409, "KEY_REUSED");

    // A repeated count is answered too, although the number the admin saw is no longer the current one.
    UUID count = UUID.randomUUID();
    assertNumbers(enter(small, count, "COUNTED", 15, 20, "Count"), 15, 0, 15);
    assertNumbers(enter(small, count, "COUNTED", 15, 20, "Count"), 15, 0, 15);
    assertThat(jdbcClient.sql("select count(*) from inventory.stock_movement").query(Long.class).single()).isEqualTo(2);
  }

  @Test
  void theSameEntrySentManyTimesAtOnceChangesTheStockOnce() throws Exception {
    UUID key = UUID.randomUUID();
    try (var pool = Executors.newFixedThreadPool(8)) {
      List<Callable<Integer>> calls = new ArrayList<>();
      for (int i = 0; i < 8; i++) {
        calls.add(() -> enter(small, key, "RECEIVED", 5, null, null).getResponse().getStatus());
      }
      for (var call : pool.invokeAll(calls)) {
        assertThat(call.get()).isEqualTo(201);
      }
    }
    assertThat(AdminStockTest.<Integer>at(list("?q=TX9-S"), "$.items[0].onHand")).isEqualTo(5);
  }

  @Test
  void checksTheEntry() throws Exception {
    receive(small, 5);
    assertError(enter(small, null, "RECEIVED", 5, null, null), 400, "BAD_REQUEST");
    assertError(enter(small, UUID.randomUUID(), "PACKED", 5, null, null), 400, "BAD_REQUEST");
    assertError(enter(small, UUID.randomUUID(), "RECEIVED", 0, null, null), 422, "VALIDATION_FAILED");
    assertError(enter(small, UUID.randomUUID(), "RECEIVED", 100_001, null, null), 422, "VALIDATION_FAILED");
    assertError(enter(small, UUID.randomUUID(), "DAMAGED", 1, null, " "), 422, "VALIDATION_FAILED");
    MvcResult count = enter(small, UUID.randomUUID(), "COUNTED", -1, null, null);
    assertThat(AdminStockTest.<List<String>>at(count, "$.fieldErrors[*].field"))
        .containsExactly("quantity", "expectedOnHand", "note");
    assertError(enter(small, UUID.randomUUID(), "DAMAGED", 6, null, "x"), 409, "NOT_ENOUGH_ON_HAND");
    assertError(enter(small, UUID.randomUUID(), "COUNTED", 3, 4, "x"), 409, "STOCK_CHANGED");
    assertError(receive(UUID.randomUUID().toString(), 1), 404, "NOT_FOUND");
    assertThat(AdminStockTest.<Integer>at(list("?q=TX9-S"), "$.items[0].onHand")).isEqualTo(5);
  }

  @Test
  void aCountBelowTheReservedNumberIsSavedAndShownAsAShortfall() throws Exception {
    receive(small, 10);
    receive(medium, 10);
    reserve(small, 4);
    assertThat(AdminStockTest.<List<?>>at(list("?filter=SHORTFALL"), "$.items")).isEmpty();
    assertNumbers(enter(small, UUID.randomUUID(), "COUNTED", 3, 10, "Only 3 there"), 3, 4, 0);
    MvcResult shortfall = list("?filter=SHORTFALL");
    assertThat(AdminStockTest.<List<String>>at(shortfall, "$.items[*].variantId")).containsExactly(small);

    MvcResult waiting = admin.get("/api/v1/admin/stock/" + small + "/reservations");
    assertThat(AdminStockTest.<List<Integer>>at(waiting, "$[*].quantity")).containsExactly(4);
    assertThat(AdminStockTest.<List<String>>at(waiting, "$[*].status")).containsExactly("HELD");
  }

  @Test
  void listsSearchesAndFilters() throws Exception {
    create("Bottle", List.of("500 ml"), "BO-");
    receive(medium, 7);
    MvcResult all = list("");
    assertThat(AdminStockTest.<List<String>>at(all, "$.items[*].size")).containsExactly("500 ml", "S", "M");
    assertThat(AdminStockTest.<List<Integer>>at(all, "$.items[*].available")).containsExactly(0, 0, 7);
    assertThat(AdminStockTest.<List<String>>at(list("?filter=OUT_OF_STOCK"), "$.items[*].size"))
        .containsExactly("500 ml", "S");
    assertThat(AdminStockTest.<List<String>>at(list("?q=shirts&filter=OUT_OF_STOCK"), "$.items[*].size"))
        .containsExactly("S");
    assertThat(AdminStockTest.<List<String>>at(list("?q=tx9-m"), "$.items[*].size")).containsExactly("M");
    assertThat(AdminStockTest.<List<?>>at(list("?q=tx9_m"), "$.items")).isEmpty(); // _ is not a wildcard
    assertError(list("?filter=WRONG"), 400, "BAD_REQUEST");
    assertError(admin.get("/api/v1/admin/stock/" + UUID.randomUUID() + "/movements"), 404, "NOT_FOUND");
    assertError(admin.get("/api/v1/admin/stock/" + UUID.randomUUID() + "/reservations"), 404, "NOT_FOUND");
  }

  @Test
  void aVariantSwitchedOffIsListedOnlyWhileItHasStock() throws Exception {
    receive(medium, 1);
    jdbcClient.sql("update catalogue.product_variant set active = false").update();
    assertThat(AdminStockTest.<List<String>>at(list(""), "$.items[*].size")).containsExactly("M");
  }

  @Test
  void countsTheCustomersWaitingForAnItem() throws Exception {
    new Browser(mockMvc).login("ravi");
    jdbcClient.sql("""
            insert into notification.stock_alert (id, account_id, variant_id, status, expires_at)
            select gen_random_uuid(), a.id, cast(:variant as uuid), 'WAITING', now() + interval '1 day'
            from customer.account a where a.contact_email = 'ravi@example.com'""")
        .param("variant", small).update();
    assertThat(AdminStockTest.<List<Integer>>at(list("?q=shirt"), "$.items[*].waitingCustomers")).containsExactly(1, 0);
  }

  @Test
  void announcesAnItemThatIsBackInStock() throws Exception {
    receive(small, 5);
    receive(small, 5);
    assertThat(applicationEvents.stream(VariantBackInStock.class))
        .containsExactly(new VariantBackInStock(UUID.fromString(small)));
  }
}

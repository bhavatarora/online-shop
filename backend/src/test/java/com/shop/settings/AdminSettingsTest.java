package com.shop.settings;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.TestClock;
import com.shop.delivery.DeliveryApi;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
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

/** Settings and PIN codes as the admin page uses them. */
@ShopTest
@AutoConfigureMockMvc
class AdminSettingsTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired SettingsApi settingsApi;
  @Autowired DeliveryApi deliveryApi;
  @Autowired TestClock testClock;

  final JsonMapper jsonMapper = JsonMapper.builder().build();
  Browser admin;

  @BeforeEach
  void logIn() throws Exception {
    admin = new Browser(mockMvc);
    admin.login("admin");
  }

  @AfterEach
  void restore() {
    testClock.reset();
    settingsApi.update(Map.of("delivery.charge-paise", "2000", "notification.shop-name", "HappyBag"), null);
    jdbcClient.sql("delete from settings.setting_change").update();
    jdbcClient.sql("delete from delivery.service_area").update();
  }

  private MvcResult send(HttpMethod method, String path, Object body) throws Exception {
    return admin.perform(admin.withCsrf(MockMvcRequestBuilders.request(method, "/api/v1/admin" + path)
        .contentType("application/json").content(jsonMapper.writeValueAsString(body))));
  }

  private static <T> T at(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(), path);
  }

  private static void assertError(MvcResult r, int status, String code) throws Exception {
    assertThat(r.getResponse().getStatus()).isEqualTo(status);
    assertThat(AdminSettingsTest.<String>at(r, "$.code")).isEqualTo(code);
  }

  @Test
  void changesSettingsWithHistoryAndTheShopShowsThemAtOnce() throws Exception {
    MvcResult all = admin.get("/api/v1/admin/settings");
    assertThat(AdminSettingsTest.<List<?>>at(all, "$")).hasSize(17);
    assertThat(AdminSettingsTest.<List<Integer>>at(all, "$[?(@.key == 'delivery.charge-paise')].max")).containsExactly(100_000);

    MvcResult saved = send(HttpMethod.PUT, "/settings", Map.of("delivery.charge-paise", "4900", "notification.shop-name", "Shanti Store"));
    assertThat(saved.getResponse().getStatus()).isEqualTo(200);
    MvcResult info = new Browser(mockMvc).get("/api/v1/shop-info");
    assertThat(AdminSettingsTest.<String>at(info, "$.name")).isEqualTo("Shanti Store");
    assertThat(AdminSettingsTest.<Integer>at(info, "$.delivery.chargePaise")).isEqualTo(4900);

    MvcResult changes = admin.get("/api/v1/admin/settings/changes");
    assertThat(AdminSettingsTest.<List<String>>at(changes, "$.items[?(@.key == 'delivery.charge-paise')].oldValue")).containsExactly("2000");
    assertThat(AdminSettingsTest.<List<String>>at(changes, "$.items[*].actorName")).containsOnly("Admin").hasSize(2);
  }

  @Test
  void refusesValuesOutsideTheLimits() throws Exception {
    MvcResult bad = send(HttpMethod.PUT, "/settings", Map.of("delivery.charge-paise", "100001", "notification.shop-name", "New"));
    assertError(bad, 422, "VALIDATION_FAILED");
    assertThat(AdminSettingsTest.<String>at(bad, "$.fieldErrors[0].field")).isEqualTo("delivery.charge-paise");
    assertThat(settingsApi.text("notification.shop-name")).isEqualTo("HappyBag");
  }

  @Test
  void changesNeedARecentLogin() throws Exception {
    // The admin stays logged in by working, but the login itself is older than 5 minutes.
    for (int i = 0; i < 4; i++) {
      testClock.advance(Duration.ofSeconds(90));
      admin.get("/api/v1/admin/settings");
    }
    assertError(send(HttpMethod.PUT, "/settings", Map.of("delivery.charge-paise", "1")), 403, "RECENT_LOGIN_REQUIRED");
    assertError(send(HttpMethod.POST, "/service-areas", Map.of("pinCodes", List.of("560038"))), 403, "RECENT_LOGIN_REQUIRED");
    assertError(send(HttpMethod.PUT, "/service-areas/560038", Map.of("active", false)), 403, "RECENT_LOGIN_REQUIRED");
    assertThat(admin.get("/api/v1/admin/settings").getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  void addsNamesAndSwitchesPinCodes() throws Exception {
    assertThat(send(HttpMethod.POST, "/service-areas", Map.of("pinCodes", List.of(" 560038 ", "560001", "560038"), "areaName", "Bengaluru"))
        .getResponse().getStatus()).isEqualTo(204);
    assertThat(deliveryApi.delivers("560038")).isTrue();
    assertThat(deliveryApi.delivers("110001")).isFalse();

    send(HttpMethod.PUT, "/service-areas/560038", Map.of("areaName", "Indiranagar", "active", false));
    assertThat(deliveryApi.delivers("560038")).isFalse();
    send(HttpMethod.POST, "/service-areas", Map.of("pinCodes", List.of("560038"))); // on again, and keeps its name
    assertThat(deliveryApi.delivers("560038")).isTrue();
    MvcResult found = admin.get("/api/v1/admin/service-areas?q=indira");
    assertThat(AdminSettingsTest.<List<String>>at(found, "$.items[*].pinCode")).containsExactly("560038");
    assertThat(AdminSettingsTest.<List<String>>at(admin.get("/api/v1/admin/service-areas?q=5600"), "$.items[*].pinCode"))
        .containsExactly("560001", "560038");
    assertThat(AdminSettingsTest.<List<?>>at(admin.get("/api/v1/admin/service-areas?q=_"), "$.items")).isEmpty();
    assertError(send(HttpMethod.PUT, "/service-areas/999999", Map.of("active", true)), 404, "NOT_FOUND");

    MvcResult changes = admin.get("/api/v1/admin/settings/changes");
    assertThat(AdminSettingsTest.<List<String>>at(changes, "$.items[?(@.key == 'delivery.pin.560038')].newValue"))
        .containsExactly("active, Indiranagar", "inactive, Indiranagar", "active, Bengaluru");
  }

  @Test
  void refusesWrongPinCodesAndTooMany() throws Exception {
    MvcResult wrong = send(HttpMethod.POST, "/service-areas", Map.of("pinCodes", List.of("560038", "56003", "012345", "abc")));
    assertError(wrong, 422, "VALIDATION_FAILED");
    assertThat(AdminSettingsTest.<String>at(wrong, "$.fieldErrors[0].message")).contains("56003", "012345", "abc").doesNotContain("560038");
    assertThat(deliveryApi.noServiceAreasYet()).isTrue();
    assertError(send(HttpMethod.POST, "/service-areas", Map.of("pinCodes", List.of())), 422, "VALIDATION_FAILED");

    List<String> many = IntStream.range(0, 1001).mapToObj(i -> String.valueOf(110_000 + i)).toList();
    assertError(send(HttpMethod.POST, "/service-areas", Map.of("pinCodes", many)), 422, "VALIDATION_FAILED");
    assertThat(send(HttpMethod.POST, "/service-areas", Map.of("pinCodes", many.subList(0, 1000))).getResponse().getStatus()).isEqualTo(204);
    assertThat(AdminSettingsTest.<Integer>at(admin.get("/api/v1/admin/service-areas"), "$.totalItems")).isEqualTo(1000);
  }
}

package com.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jayway.jsonpath.JsonPath;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Platform administrators provision shops; ordinary tenant admins cannot see or change other tenants. */
@ShopTest
@AutoConfigureMockMvc
class TenantAdminTest {

  private static final String MANAGED_HOST = "managed.test";
  private static final String RENAMED_HOST = "www.managed.test";

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;

  private final List<UUID> created = new ArrayList<>();

  private Browser platformAdmin() throws Exception {
    Browser browser = new Browser(mockMvc);
    browser.login("admin");
    return browser;
  }

  private static String json(MvcResult result, String path) throws Exception {
    Object value = JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
    return value == null ? null : value.toString();
  }

  private static MvcResult postJson(Browser browser, String path, String body) throws Exception {
    return browser.perform(browser.withCsrf(post(path).contentType(MediaType.APPLICATION_JSON).content(body)));
  }

  private static MvcResult putJson(Browser browser, String path, String body) throws Exception {
    return browser.perform(browser.withCsrf(put(path).contentType(MediaType.APPLICATION_JSON).content(body)));
  }

  private Browser loginAs(String host, String email) throws Exception {
    Browser browser = new Browser(mockMvc, host);
    browser.get("/api/v1/auth/google");
    browser.perform(browser.withCsrf(post("/api/v1/dev/google").param("choice", "other")
        .param("name", "Shop Admin").param("email", email)));
    return browser;
  }

  @AfterEach
  void removeCreatedTenants() {
    for (UUID id : created) {
      TenantInfo tenant = new TenantInfo(id, "test", "http://localhost", null);
      TenantContext.run(tenant, () -> {
        for (String table : List.of("settings.setting_change", "settings.setting", "identity.user_history",
            "identity.login_method", "identity.app_user", "customer.address", "customer.account",
            "tenant.tenant_domain", "tenant.tenant")) {
          jdbcClient.sql("delete from " + table).update();
        }
      });
    }
    created.clear();
  }

  @Test
  void platformAdminProvisionsUpdatesAndDeactivatesAShop() throws Exception {
    Browser platform = platformAdmin();
    MvcResult createdResult = postJson(platform, "/api/v1/admin/tenants", """
        {"name":"Managed Shop","publicUrl":"http://managed.test:3000",
         "adminEmails":["managed-admin@example.com"],"adminNotifyEmail":"managed-owner@example.com",
         "domains":["managed.test"]}""");
    assertThat(createdResult.getResponse().getStatus())
        .as(createdResult.getResponse().getContentAsString()).isEqualTo(201);
    UUID id = UUID.fromString(json(createdResult, "$.id"));
    created.add(id);
    assertThat(json(createdResult, "$.name")).isEqualTo("Managed Shop");
    assertThat(json(createdResult, "$.publicUrl")).isEqualTo("http://managed.test:3000");
    assertThat(json(createdResult, "$.active")).isEqualTo("true");
    assertThat(json(createdResult, "$.adminEmails[0]")).isEqualTo("managed-admin@example.com");
    assertThat(json(createdResult, "$.adminNotifyEmail")).isEqualTo("managed-owner@example.com");
    assertThat(json(createdResult, "$.domains[0]")).isEqualTo(MANAGED_HOST);

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/shop-info")
            .header("X-Shop-Host", MANAGED_HOST))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.name")
            .value("Managed Shop"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.publicUrl")
            .value("http://managed.test:3000"));

    Browser tenantAdmin = loginAs(MANAGED_HOST, "managed-admin@example.com");
    assertThat(json(tenantAdmin.get("/api/v1/me"), "$.role")).isEqualTo("ADMIN");
    assertThat(tenantAdmin.get("/api/v1/admin/tenants").getResponse().getStatus()).isEqualTo(403);

    MvcResult updated = putJson(platform, "/api/v1/admin/tenants/" + id, """
        {"name":"Renamed Shop","publicUrl":"https://www.managed.test","active":true,
         "adminEmails":["managed-admin@example.com"],"adminNotifyEmail":null,
         "domains":["www.managed.test"]}""");
    assertThat(updated.getResponse().getStatus()).as(updated.getResponse().getContentAsString()).isEqualTo(200);
    assertThat(json(updated, "$.name")).isEqualTo("Renamed Shop");
    assertThat(json(updated, "$.domains[0]")).isEqualTo(RENAMED_HOST);

    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/shop-info")
            .header("X-Shop-Host", MANAGED_HOST))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/shop-info")
            .header("X-Shop-Host", RENAMED_HOST))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.name")
            .value("Renamed Shop"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.publicUrl")
            .value("https://www.managed.test"));

    MvcResult deactivated = putJson(platform, "/api/v1/admin/tenants/" + id, """
        {"name":"Renamed Shop","publicUrl":"https://www.managed.test","active":false,
         "adminEmails":["managed-admin@example.com"],"adminNotifyEmail":null,
         "domains":["www.managed.test"]}""");
    assertThat(deactivated.getResponse().getStatus()).isEqualTo(200);
    assertThat(json(deactivated, "$.active")).isEqualTo("false");
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/shop-info")
            .header("X-Shop-Host", RENAMED_HOST))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
  }

  @Test
  void invalidOrTakenDomainsAreRefusedWithoutCreatingAShop() throws Exception {
    Browser platform = platformAdmin();
    MvcResult duplicate = postJson(platform, "/api/v1/admin/tenants", """
        {"name":"Copy Cat","publicUrl":"http://second.test:3000","adminEmails":[],"adminNotifyEmail":null,
         "domains":["second.test"]}""");
    assertThat(duplicate.getResponse().getStatus()).isEqualTo(422);
    assertThat(json(duplicate, "$.fieldErrors[0].field")).isEqualTo("domains");

    MvcResult missingHost = postJson(platform, "/api/v1/admin/tenants", """
        {"name":"No Host","publicUrl":"http://shop.test:3000","adminEmails":[],
         "domains":["other.test"]}""");
    assertThat(missingHost.getResponse().getStatus()).isEqualTo(422);
    assertThat(json(missingHost, "$.fieldErrors[0].field")).isEqualTo("domains");

    MvcResult missingName = postJson(platform, "/api/v1/admin/tenants", """
        {"name":"","publicUrl":"http://shop.test:3000","adminEmails":[],
         "domains":["shop.test"]}""");
    assertThat(missingName.getResponse().getStatus()).isEqualTo(422);
    assertThat(json(missingName, "$.fieldErrors[0].field")).isEqualTo("name");

    assertThat(platform.get("/api/v1/admin/tenants").getResponse().getContentAsString())
        .doesNotContain("Copy Cat").doesNotContain("No Host");
  }
}

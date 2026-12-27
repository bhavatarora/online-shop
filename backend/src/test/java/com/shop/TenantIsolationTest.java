package com.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.shop.identity.UserRole;
import com.shop.identity.domain.LoginService;
import com.shop.shared.Ids;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Every website address opens its own shop, and PostgreSQL hides each shop's rows from the others. */
@ShopTest
@AutoConfigureMockMvc
class TenantIsolationTest {

  private static final String SECOND_HOST = "second.test";
  private static final String PRODUCT_SLUG = "tenant-secret-shirt";
  private static final List<String> TEST_EMAILS = List.of("ravi@example.com", "second-admin@example.com");

  private static final String SECOND_ADMIN = "second-admin@example.com";

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired TenantDirectory tenantDirectory;
  @Autowired LoginService loginService;

  private TenantInfo secondTenant() {
    return tenantDirectory.resolve(SECOND_HOST).orElseThrow();
  }

  @AfterEach
  void cleanUp() {
    TenantContext.run(TenantContext.DEFAULT_TENANT, () -> {
      jdbcClient.sql("delete from catalogue.product where slug = :slug").param("slug", PRODUCT_SLUG).update();
      deleteAccounts(List.of(SECOND_ADMIN));
    });
    TenantContext.run(secondTenant(), () -> deleteAccounts(TEST_EMAILS));
  }

  private void deleteAccounts(List<String> emails) {
    for (String email : emails) {
      jdbcClient.sql("delete from identity.user_history where user_id in (select id from identity.app_user"
              + " where account_id in (select id from customer.account where contact_email = :email))")
          .param("email", email).update();
      jdbcClient.sql("delete from identity.login_method where email = :email").param("email", email).update();
      jdbcClient.sql("delete from identity.app_user where account_id in (select id from customer.account"
              + " where contact_email = :email)")
          .param("email", email).update();
      jdbcClient.sql("delete from customer.account where contact_email = :email").param("email", email).update();
    }
  }

  private UUID accountId(String email) {
    return jdbcClient.sql("""
            select u.account_id from identity.login_method m join identity.app_user u on u.id = m.user_id
            where m.email = :email order by m.created_at desc limit 1""")
        .param("email", email).query(UUID.class).single();
  }

  private void publishProduct() {
    UUID id = Ids.newId();
    jdbcClient.sql("""
            insert into catalogue.product (id, name, slug, description, keywords, search_text, mrp_paise, discount_percent,
              price_paise, status, updated_by)
            values (:id, 'Tenant Secret Shirt', :slug, 'Good', '', ' tenant secret shirt', 1000, 0, 1000,
              'PUBLISHED', :id)""")
        .param("id", id).param("slug", PRODUCT_SLUG).update();
  }

  @Test
  void shopInfoAndUnknownHostsComeFromTheWebsiteAddress() throws Exception {
    mockMvc.perform(get("/api/v1/shop-info"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.name").value("HappyBag"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.publicUrl")
            .value("http://localhost:3000"));

    mockMvc.perform(get("/api/v1/shop-info").header("X-Shop-Host", SECOND_HOST))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.name").value("Second Store"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.publicUrl")
            .value("http://second.test:3000"));

    mockMvc.perform(get("/api/v1/shop-info").header("X-Shop-Host", "unknown.test"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
  }

  @Test
  void customersDataAndSessionsStayInsideTheirShop() throws Exception {
    TenantInfo second = secondTenant();
    Browser defaultRavi = new Browser(mockMvc);
    defaultRavi.login("ravi");
    Browser secondRavi = new Browser(mockMvc, SECOND_HOST);
    secondRavi.login("ravi");

    UUID defaultAccount = accountId("ravi@example.com");
    UUID secondAccount = TenantContext.call(second, () -> accountId("ravi@example.com"));
    assertThat(secondAccount).isNotEqualTo(defaultAccount);

    // The same product address exists only in the shop that published it.
    publishProduct();
    mockMvc.perform(get("/api/v1/products/" + PRODUCT_SLUG))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    mockMvc.perform(get("/api/v1/products/" + PRODUCT_SLUG).header("X-Shop-Host", SECOND_HOST))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());

    // Row-level security hides the default shop's account and refuses to change it from the second shop.
    assertThat(TenantContext.call(second, () -> jdbcClient.sql("select count(*) from customer.account where id = :id")
        .param("id", defaultAccount).query(Long.class).single())).isZero();
    assertThat(TenantContext.call(second, () -> jdbcClient.sql("update customer.account set name = 'Changed' where id = :id")
        .param("id", defaultAccount).update())).isZero();
    assertThat(jdbcClient.sql("select name from customer.account where id = :id").param("id", defaultAccount)
        .query(String.class).single()).isEqualTo("Ravi Kumar");

    // A session cookie from one shop does not sign the visitor in to the other.
    Cookie cookie = new Cookie(Browser.SESSION_COOKIE, defaultRavi.cookie(Browser.SESSION_COOKIE));
    MvcResult foreignSession = mockMvc.perform(get("/api/v1/account").header("X-Shop-Host", SECOND_HOST).cookie(cookie))
        .andReturn();
    assertThat(foreignSession.getResponse().getStatus()).isEqualTo(401);
  }

  @Test
  void eachShopChoosesItsOwnAdmins() {
    TenantInfo second = secondTenant();
    LoginService.GoogleIdentity identity = new LoginService.GoogleIdentity(
        "tenant-admin-subject", "second-admin@example.com", true, "Second Admin");

    LoginService.LoggedIn defaultLogin = (LoginService.LoggedIn) TenantContext.call(
        TenantContext.DEFAULT_TENANT, () -> loginService.login(identity));
    LoginService.LoggedIn secondLogin = (LoginService.LoggedIn) TenantContext.call(second, () -> loginService.login(identity));

    assertThat(defaultLogin.role()).isEqualTo(UserRole.CUSTOMER);
    assertThat(secondLogin.role()).isEqualTo(UserRole.ADMIN);
    assertThat(secondLogin.accountId()).isNotEqualTo(defaultLogin.accountId());
  }
}

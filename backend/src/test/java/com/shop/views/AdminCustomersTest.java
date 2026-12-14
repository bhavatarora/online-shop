package com.shop.views;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Admin customers: list, search, details, block and unblock. */
@ShopTest
@AutoConfigureMockMvc
class AdminCustomersTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;

  Browser admin;
  String raviId;

  @BeforeEach
  void setUp() throws Exception {
    new Browser(mockMvc).login("ravi");
    new Browser(mockMvc).login("priya");
    admin = new Browser(mockMvc);
    admin.login("admin");
    raviId = jdbcClient.sql("select u.account_id::text from identity.app_user u join identity.login_method m"
        + " on m.user_id = u.id where m.email = 'ravi@example.com'").query(String.class).single();
    jdbcClient.sql("update customer.account set phone = '+919876500001' where id = cast(:id as uuid)").param("id", raviId).update();
  }

  @AfterEach
  void cleanUp() {
    jdbcClient.sql("update identity.app_user set status = 'ACTIVE'").update();
    jdbcClient.sql("delete from identity.user_history").update();
  }

  private static <T> T json(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(), path);
  }

  private MvcResult search(String q) throws Exception {
    return admin.perform(MockMvcRequestBuilders.get("/api/v1/admin/customers").param("q", q));
  }

  private MvcResult post(Browser b, String path, String reason) throws Exception {
    return b.perform(b.withCsrf(MockMvcRequestBuilders.post(path).contentType("application/json")
        .content(reason == null ? "{}" : "{\"reason\":\"" + reason + "\"}")));
  }

  @Test
  void listsCustomersWithSearchInNamePhoneAndEmail() throws Exception {
    MvcResult all = admin.get("/api/v1/admin/customers");
    assertThat((Integer) json(all, "$.size")).isEqualTo(50);
    List<String> emails = json(all, "$.items[*].email");
    assertThat(emails).contains("ravi@example.com", "priya@example.com", "admin@example.com");

    assertThat((List<String>) json(search("RAVI"), "$.items[*].email")).containsExactly("ravi@example.com");
    assertThat((List<String>) json(search("+91 98765 00001"), "$.items[*].email")).containsExactly("ravi@example.com");
    assertThat((List<String>) json(search("priya@"), "$.items[*].email")).containsExactly("priya@example.com");
    assertThat((List<?>) json(search("%"), "$.items")).isEmpty();
    assertThat((List<?>) json(search("_"), "$.items")).isEmpty();
    MvcResult ravi = search("ravi");
    assertThat(json(ravi, "$.items[0].userStatus").toString()).isEqualTo("ACTIVE");
    assertThat(json(ravi, "$.items[0].orderCount").toString()).isEqualTo("0");
  }

  @Test
  void blockLogsTheCustomerOutEverywhereAndKeepsTheHistory() throws Exception {
    Browser raviPhone = new Browser(mockMvc);
    raviPhone.login("ravi");
    Browser raviLaptop = new Browser(mockMvc);
    raviLaptop.login("ravi");

    MvcResult blocked = post(admin, "/api/v1/admin/customers/" + raviId + "/block", "Repeated fake orders");
    assertThat(blocked.getResponse().getStatus()).isEqualTo(200);
    assertThat(json(blocked, "$.userStatus").toString()).isEqualTo("BLOCKED");
    assertThat(json(blocked, "$.userHistory[0].action").toString()).isEqualTo("BLOCKED");
    assertThat(json(blocked, "$.userHistory[0].reason").toString()).isEqualTo("Repeated fake orders");
    assertThat(json(blocked, "$.userHistory[0].actorName").toString()).isEqualTo("Admin");

    assertThat(json(raviPhone.get("/api/v1/me"), "$.loggedIn").toString()).isEqualTo("false");
    assertThat(json(raviLaptop.get("/api/v1/me"), "$.loggedIn").toString()).isEqualTo("false");
    assertThat(new Browser(mockMvc).login("ravi").getResponse().getRedirectedUrl()).endsWith("/login?error=blocked");

    MvcResult again = post(admin, "/api/v1/admin/customers/" + raviId + "/block", "Twice");
    assertThat(again.getResponse().getStatus()).isEqualTo(409);
    assertThat(json(again, "$.code").toString()).isEqualTo("STATUS_CHANGED");

    MvcResult unblocked = post(admin, "/api/v1/admin/customers/" + raviId + "/unblock", "Spoke on the phone");
    assertThat(json(unblocked, "$.userStatus").toString()).isEqualTo("ACTIVE");
    assertThat((List<String>) json(unblocked, "$.userHistory[*].action")).containsExactly("UNBLOCKED", "BLOCKED");
    assertThat(new Browser(mockMvc).login("ravi").getResponse().getRedirectedUrl()).doesNotContain("error");
  }

  @Test
  void blockNeedsAReasonAndAnAdminCannotBlockThemselves() throws Exception {
    MvcResult noReason = post(admin, "/api/v1/admin/customers/" + raviId + "/block", null);
    assertThat(noReason.getResponse().getStatus()).isEqualTo(422);
    assertThat(json(noReason, "$.fieldErrors[0].field").toString()).isEqualTo("reason");

    String adminAccount = jdbcClient.sql("select u.account_id::text from identity.app_user u join identity.login_method m"
        + " on m.user_id = u.id where m.email = 'admin@example.com'").query(String.class).single();
    MvcResult self = post(admin, "/api/v1/admin/customers/" + adminAccount + "/block", "Testing");
    assertThat(self.getResponse().getStatus()).isEqualTo(403);
    assertThat(json(admin.get("/api/v1/me"), "$.loggedIn").toString()).isEqualTo("true");
  }

  @Test
  void unknownCustomerIsNotFound() throws Exception {
    assertThat(admin.get("/api/v1/admin/customers/" + java.util.UUID.randomUUID()).getResponse().getStatus())
        .isEqualTo(404);
  }
}

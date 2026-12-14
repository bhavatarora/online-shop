package com.shop.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** My account: name and phone, addresses, and that one customer never sees another's addresses. */
@ShopTest
@AutoConfigureMockMvc
class MyAccountTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;

  @AfterEach
  void cleanUp() {
    jdbcClient.sql("delete from customer.address").update();
  }

  private Browser login(String who) throws Exception {
    Browser b = new Browser(mockMvc);
    b.login(who);
    return b;
  }

  private static MvcResult send(Browser b, HttpMethod method, String path, String json) throws Exception {
    var request = MockMvcRequestBuilders.request(method, path).contentType("application/json").content(json);
    return b.perform(method == HttpMethod.GET ? request : b.withCsrf(request));
  }

  private static String address(String name, String pin, boolean makeDefault) {
    return """
        {"recipientName":"%s","phone":"98765 43210","line1":"12, 3rd Cross","line2":null,"landmark":"Near the park",
         "city":"Bengaluru","state":"KARNATAKA","pinCode":"%s","isDefault":%s}""".formatted(name, pin, makeDefault);
  }

  private static <T> T json(MvcResult r, String path) throws Exception {
    return JsonPath.read(r.getResponse().getContentAsString(), path);
  }

  @Test
  void showsAndChangesNameAndPhoneButNotEmail() throws Exception {
    Browser ravi = login("ravi");
    MvcResult account = ravi.get("/api/v1/account");
    assertThat(json(account, "$.name").toString()).isEqualTo("Ravi Kumar");
    assertThat(json(account, "$.email").toString()).isEqualTo("ravi@example.com");

    MvcResult changed = send(ravi, HttpMethod.PUT, "/api/v1/account",
        "{\"name\":\"  Ravi K  \",\"phone\":\"098765 43210\",\"email\":\"other@example.com\"}");
    assertThat(changed.getResponse().getStatus()).isEqualTo(200);
    assertThat(json(changed, "$.name").toString()).isEqualTo("Ravi K");
    assertThat(json(changed, "$.phone").toString()).isEqualTo("+919876543210");
    assertThat(json(changed, "$.email").toString()).isEqualTo("ravi@example.com");

    MvcResult bad = send(ravi, HttpMethod.PUT, "/api/v1/account", "{\"name\":\" \",\"phone\":\"12345\"}");
    assertThat(bad.getResponse().getStatus()).isEqualTo(422);
    assertThat(json(bad, "$.fieldErrors[*].field").toString()).contains("name").contains("phone");
    send(ravi, HttpMethod.PUT, "/api/v1/account", "{\"name\":\"Ravi Kumar\",\"phone\":null}");
  }

  @Test
  void firstAddressBecomesTheDefaultAndTheDefaultCanMove() throws Exception {
    Browser ravi = login("ravi");
    MvcResult home = send(ravi, HttpMethod.POST, "/api/v1/addresses", address("Ravi Kumar", "560038", false));
    assertThat(home.getResponse().getStatus()).isEqualTo(201);
    assertThat((Boolean) json(home, "$.isDefault")).isTrue();
    assertThat(json(home, "$.phone").toString()).isEqualTo("+919876543210");
    String homeId = json(home, "$.id");

    MvcResult office = send(ravi, HttpMethod.POST, "/api/v1/addresses", address("Ravi at work", "560001", false));
    assertThat((Boolean) json(office, "$.isDefault")).isFalse();
    String officeId = json(office, "$.id");

    send(ravi, HttpMethod.PUT, "/api/v1/addresses/" + officeId, address("Ravi at work", "560001", true));
    MvcResult list = ravi.get("/api/v1/addresses");
    assertThat(json(list, "$[0].id").toString()).isEqualTo(officeId);
    assertThat(json(list, "$[?(@.isDefault == true)].id").toString()).isEqualTo("[\"" + officeId + "\"]");

    // Deleting the default makes the newest remaining address the default.
    MvcResult third = send(ravi, HttpMethod.POST, "/api/v1/addresses", address("Parents", "570001", false));
    String thirdId = json(third, "$.id");
    assertThat(send(ravi, HttpMethod.DELETE, "/api/v1/addresses/" + officeId, "").getResponse().getStatus()).isEqualTo(204);
    MvcResult after = ravi.get("/api/v1/addresses");
    assertThat(json(after, "$.length()").toString()).isEqualTo("2");
    assertThat(json(after, "$[?(@.isDefault == true)].id").toString()).isEqualTo("[\"" + thirdId + "\"]");
    assertThat(json(after, "$[*].id").toString()).contains(homeId);
  }

  @Test
  void checksEveryField() throws Exception {
    Browser ravi = login("ravi");
    MvcResult bad = send(ravi, HttpMethod.POST, "/api/v1/addresses", """
        {"recipientName":" ","phone":"12345","line1":"","city":"","state":null,"pinCode":"060038"}""");
    assertThat(bad.getResponse().getStatus()).isEqualTo(422);
    List<String> fields = json(bad, "$.fieldErrors[*].field");
    assertThat(fields).containsExactlyInAnyOrder("recipientName", "phone", "line1", "city", "state", "pinCode");
    MvcResult wrongState = send(ravi, HttpMethod.POST, "/api/v1/addresses",
        address("Ravi", "560038", false).replace("KARNATAKA", "ATLANTIS"));
    assertThat(wrongState.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  void keepsAtMostTenAddresses() throws Exception {
    Browser ravi = login("ravi");
    for (int i = 0; i < 10; i++) {
      assertThat(send(ravi, HttpMethod.POST, "/api/v1/addresses", address("Ravi " + i, "560038", false))
          .getResponse().getStatus()).isEqualTo(201);
    }
    MvcResult eleventh = send(ravi, HttpMethod.POST, "/api/v1/addresses", address("Ravi 11", "560038", false));
    assertThat(eleventh.getResponse().getStatus()).isEqualTo(422);
  }

  @Test
  void anotherCustomersAddressIsNotFoundAndUnchanged() throws Exception {
    Browser priya = login("priya");
    String priyas = json(send(priya, HttpMethod.POST, "/api/v1/addresses", address("Priya Sharma", "600001", false)), "$.id");
    Browser ravi = login("ravi");

    assertThat(ravi.get("/api/v1/addresses").getResponse().getContentAsString()).doesNotContain(priyas, "Priya");
    assertThat(send(ravi, HttpMethod.PUT, "/api/v1/addresses/" + priyas, address("Changed by Ravi", "560038", true))
        .getResponse().getStatus()).isEqualTo(404);
    assertThat(send(ravi, HttpMethod.DELETE, "/api/v1/addresses/" + priyas, "").getResponse().getStatus()).isEqualTo(404);

    MvcResult hers = priya.get("/api/v1/addresses");
    assertThat(json(hers, "$[0].recipientName").toString()).isEqualTo("Priya Sharma");
    assertThat((Boolean) json(hers, "$[0].isDefault")).isTrue();
  }
}

package com.shop.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.shop.ShopTest;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

/** A real provider can use one shared callback address; the tenant ID in the path chooses the shop. */
@ShopTest
@AutoConfigureMockMvc
class TenantWebhookTest {

  private static final String SIGNATURE = "X-Signature";
  private static final String SECRET = "test-secret";

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired TenantDirectory tenantDirectory;

  private final UUID eventId = UUID.randomUUID();

  private TenantInfo secondTenant() {
    return tenantDirectory.resolve("second.test").orElseThrow();
  }

  @AfterEach
  void removeMessage() {
    TenantContext.run(secondTenant(), () -> jdbcClient.sql(
            "delete from payments.provider_message where provider_event_id = :id")
        .param("id", eventId.toString()).update());
  }

  private static String sign(byte[] body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(body));
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  @Test
  void theTenantPathChoosesTheShopAndRlsKeepsTheMessageThere() throws Exception {
    TenantInfo second = secondTenant();
    byte[] body = ("""
        {"eventId":"%s","type":"PAYMENT_FAILED","paymentRef":null,"refundRef":null,"amountPaise":0}"""
        .formatted(eventId)).getBytes(StandardCharsets.UTF_8);
    mockMvc.perform(post("/api/v1/payments/webhook/simulator/" + second.id())
            .contentType(MediaType.APPLICATION_JSON).header(SIGNATURE, sign(body)).content(body))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

    assertThat(jdbcClient.sql("select count(*) from payments.provider_message where provider_event_id = :id")
        .param("id", eventId.toString()).query(Long.class).single()).isZero();
    assertThat(TenantContext.call(second, () -> jdbcClient.sql(
            "select count(*) from payments.provider_message where provider_event_id = :id")
        .param("id", eventId.toString()).query(Long.class).single())).isEqualTo(1);
  }

  @Test
  void anUnknownTenantPathIsNotFound() throws Exception {
    byte[] body = ("""
        {"eventId":"%s","type":"PAYMENT_FAILED","paymentRef":null,"refundRef":null,"amountPaise":0}"""
        .formatted(eventId)).getBytes(StandardCharsets.UTF_8);
    mockMvc.perform(post("/api/v1/payments/webhook/simulator/" + UUID.randomUUID())
            .contentType(MediaType.APPLICATION_JSON).header(SIGNATURE, sign(body)).content(body))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
  }
}

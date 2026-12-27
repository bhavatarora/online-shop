package com.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The API description is written to {@code frontend/lib/api/openapi.json}, which the frontend generates its
 * TypeScript client from.
 */
@ShopTest
@AutoConfigureMockMvc
class ApiDocsAndShopInfoTest {

  static final Path FRONTEND_COPY = Path.of("..", "frontend", "lib", "api", "openapi.json");

  @Autowired MockMvc mockMvc;

  @Test
  void shopInfoComesFromTheSettings() throws Exception {
    mockMvc.perform(get("/api/v1/shop-info"))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.name").value("HappyBag"))
        .andExpect(jsonPath("$.publicUrl").value("http://localhost:3000"))
        .andExpect(jsonPath("$.delivery.chargePaise").value(2000))
        .andExpect(jsonPath("$.delivery.freeFromPaise").value(50000))
        .andExpect(jsonPath("$.returnPolicy.accepted").value(true))
        .andExpect(jsonPath("$.returnPolicy.days").value(7))
        .andExpect(jsonPath("$.returnPolicy.reasons.length()").value(3))
        // The test profile uses the payment simulator, so online payment is offered.
        .andExpect(jsonPath("$.paymentMethods[0]").value("ONLINE"))
        .andExpect(jsonPath("$.paymentMethods[1]").value("COD"));
  }

  @Test
  void apiDescriptionListsShopInfoWithRequiredFields() throws Exception {
    String json = mockMvc.perform(get("/api/v1/openapi"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/shop-info'].get").exists())
        .andExpect(jsonPath("$.components.schemas.ShopInfo.required.length()").value(8))
        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    Files.createDirectories(FRONTEND_COPY.getParent());
    Files.writeString(FRONTEND_COPY, json + "\n", StandardCharsets.UTF_8);
    assertThat(FRONTEND_COPY).exists();
  }

  @Test
  void swaggerUiOpens() throws Exception {
    mockMvc.perform(get("/api/v1/swagger-ui/index.html")).andExpect(status().isOk());
  }
}

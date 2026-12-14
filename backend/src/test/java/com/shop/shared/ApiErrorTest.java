package com.shop.shared;

import static org.hamcrest.Matchers.matchesPattern;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The error format, the request ID and private answers. The test endpoints are under /api, so they
 * are called as a logged-in user, with the CSRF header for changes.
 */
@ShopTest
@AutoConfigureMockMvc
@Import(ApiErrorTest.FailingController.class)
class ApiErrorTest {

  static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}";

  record Form(@NotBlank String name, @Size(max = 6) String pinCode) {}

  @TestComponent
  @RestController
  static class FailingController {
    @GetMapping("/api/v1/test/conflict")
    void conflict() {
      throw new ApiException(ErrorCode.TOTAL_CHANGED, "total changed", Map.of("totalPaise", 1500));
    }

    @GetMapping("/api/v1/test/version")
    void version() {
      throw new OptimisticLockingFailureException("old version");
    }

    @GetMapping("/api/v1/test/crash")
    void crash() {
      throw new IllegalStateException("secret detail that must not reach the browser");
    }

    @GetMapping("/api/v1/test/ok")
    List<String> ok() {
      return List.of("fine");
    }

    @PostMapping("/api/v1/test/form")
    void form(@Valid @RequestBody Form form) {}
  }

  @Autowired MockMvc mockMvc;

  private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder get(String path) {
    return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path).with(user("ravi"));
  }


  @Test
  void apiErrorsUseProblemJsonWithCodeAndRequestId() throws Exception {
    mockMvc.perform(get("/api/v1/test/conflict"))
        .andExpect(status().isConflict())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.code").value("TOTAL_CHANGED"))
        .andExpect(jsonPath("$.title").value("The total has changed"))
        .andExpect(jsonPath("$.requestId").value(matchesPattern(UUID_PATTERN)))
        .andExpect(jsonPath("$.details.totalPaise").value(1500))
        .andExpect(jsonPath("$.fieldErrors").doesNotExist())
        .andExpect(header().string(RequestId.HEADER, matchesPattern(UUID_PATTERN)));
  }

  /** Sends a form as a logged-in customer, with the CSRF header the UI copies from its cookie. */
  private MvcResult postForm(String json) throws Exception {
    Browser ravi = new Browser(mockMvc);
    ravi.login("ravi");
    return ravi.perform(ravi.withCsrf(MockMvcRequestBuilders.post("/api/v1/test/form")
        .contentType(MediaType.APPLICATION_JSON).content(json)));
  }

  @Test
  void validationErrorsListTheFields() throws Exception {
    MvcResult result = postForm("{\"name\":\" \",\"pinCode\":\"5600381\"}");
    assertThat(result.getResponse().getStatus()).isEqualTo(422);
    String body = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(body, "$.code")).isEqualTo("VALIDATION_FAILED");
    assertThat(JsonPath.<List<String>>read(body, "$.fieldErrors[*].field")).contains("name", "pinCode");
  }

  @Test
  void brokenJsonIsBadRequest() throws Exception {
    MvcResult result = postForm("{nope");
    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.code")).isEqualTo("BAD_REQUEST");
  }

  @Test
  void unknownApiPathIsNotFound() throws Exception {
    mockMvc.perform(get("/api/v1/does-not-exist"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void staleVersionIsVersionConflict() throws Exception {
    mockMvc.perform(get("/api/v1/test/version"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
  }

  @Test
  void unexpectedErrorsHideTheirDetails() throws Exception {
    mockMvc.perform(get("/api/v1/test/crash"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("SERVER_ERROR"))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))));
  }

  @Test
  void apiAnswersAreNotCached() throws Exception {
    mockMvc.perform(get("/api/v1/test/ok"))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"));
  }

  @Test
  void aSafeRequestIdFromTheIngressIsKept() throws Exception {
    mockMvc.perform(get("/api/v1/test/ok").header(RequestId.HEADER, "ingress-1234abcd"))
        .andExpect(header().string(RequestId.HEADER, "ingress-1234abcd"));
    mockMvc.perform(get("/api/v1/test/ok").header(RequestId.HEADER, "bad id <script>"))
        .andExpect(header().string(RequestId.HEADER, matchesPattern(UUID_PATTERN)));
  }
}

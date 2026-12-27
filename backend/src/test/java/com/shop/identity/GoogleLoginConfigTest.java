package com.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.shop.Browser;
import com.shop.ShopTest;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Switching to real Google changes only settings. Without network access, this checks that the
 * browser is sent to Google with the right scopes and return address, and that the test login page is gone.
 */
@ShopTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "shop.login.provider=google",
    "spring.security.oauth2.client.registration.google.client-id=test-client-id",
    "spring.security.oauth2.client.registration.google.client-secret=test-secret"})
class GoogleLoginConfigTest {

  @Autowired MockMvc mockMvc;

  @Test
  void loginGoesToGoogleAndComesBackToTheShop() throws Exception {
    Browser b = new Browser(mockMvc);
    MvcResult start = b.get("/api/v1/auth/google?returnTo=/cart");
    assertThat(start.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:3000/api/v1/auth/oauth2/google");

    MvcResult toGoogle = b.get("/api/v1/auth/oauth2/google");
    URI google = URI.create(toGoogle.getResponse().getRedirectedUrl());
    String query = URLDecoder.decode(google.getRawQuery(), StandardCharsets.UTF_8);
    assertThat(google.getHost()).isEqualTo("accounts.google.com");
    assertThat(query).contains("client_id=test-client-id")
        .contains("redirect_uri=http://localhost:3000/api/v1/auth/google/callback")
        .contains("scope=openid email profile")
        .contains("response_type=code");
  }

  @Test
  void eachTenantRedirectsGoogleToItsOwnWebsite() throws Exception {
    Browser b = new Browser(mockMvc, "second.test");
    MvcResult start = b.get("/api/v1/auth/google?returnTo=/cart");
    assertThat(start.getResponse().getRedirectedUrl()).isEqualTo("http://second.test:3000/api/v1/auth/oauth2/google");

    MvcResult toGoogle = b.get("/api/v1/auth/oauth2/google");
    URI google = URI.create(toGoogle.getResponse().getRedirectedUrl());
    String query = URLDecoder.decode(google.getRawQuery(), StandardCharsets.UTF_8);
    assertThat(query).contains("redirect_uri=http://second.test:3000/api/v1/auth/google/callback");

    String state = query.replaceAll(".*state=([^&]+).*", "$1");
    MvcResult back = b.get("/api/v1/auth/google/callback?error=access_denied&state=" + state);
    assertThat(back.getResponse().getRedirectedUrl()).isEqualTo("http://second.test:3000/login?error=cancelled");
  }

  @Test
  void theTestLoginPageDoesNotExist() throws Exception {
    assertThat(new Browser(mockMvc).get("/api/v1/dev/google").getResponse().getStatus()).isEqualTo(404);
  }

  @Test
  void aCancelledGoogleLoginGoesBackToTheLoginPage() throws Exception {
    Browser b = new Browser(mockMvc);
    b.get("/api/v1/auth/google");
    String state = URLDecoder.decode(URI.create(b.get("/api/v1/auth/oauth2/google").getResponse().getRedirectedUrl())
        .getRawQuery(), StandardCharsets.UTF_8).replaceAll(".*state=([^&]+).*", "$1");
    MvcResult back = b.get("/api/v1/auth/google/callback?error=access_denied&state=" + state);
    assertThat(back.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:3000/login?error=cancelled");
  }
}

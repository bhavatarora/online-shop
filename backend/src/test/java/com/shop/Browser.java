package com.shop;


import jakarta.servlet.http.Cookie;
import java.net.HttpCookie;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/**
 * A browser for tests: keeps cookies between requests and, like the shop's UI, copies the XSRF-TOKEN cookie into
 * the X-XSRF-TOKEN header on changes.
 */
public class Browser {

  public static final String SESSION_COOKIE = "SHOP_SESSION";

  private final MockMvc mockMvc;
  private final String shopHost;
  private final Map<String, String> cookies = new LinkedHashMap<>();
  private final List<String> setCookieHeaders = new java.util.ArrayList<>();

  public Browser(MockMvc mockMvc) {
    this(mockMvc, null);
  }

  public Browser(MockMvc mockMvc, String shopHost) {
    this.mockMvc = mockMvc;
    this.shopHost = shopHost;
  }

  public MvcResult perform(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
    if (shopHost != null) {
      request.header("X-Shop-Host", shopHost);
    }
    if (!cookies.isEmpty()) {
      request.cookie(cookies.entrySet().stream().map(e -> new Cookie(e.getKey(), e.getValue())).toArray(Cookie[]::new));
    }
    MvcResult result = mockMvc.perform(request).andReturn();
    setCookieHeaders.clear();
    for (String header : result.getResponse().getHeaders("Set-Cookie")) {
      setCookieHeaders.add(header);
      for (HttpCookie c : HttpCookie.parse(header)) {
        if (c.getMaxAge() == 0 || c.getValue().isEmpty()) {
          cookies.remove(c.getName());
        } else {
          cookies.put(c.getName(), c.getValue());
        }
      }
    }
    return result;
  }

  public MvcResult get(String path) throws Exception {
    return perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path));
  }

  public MvcResult post(String path) throws Exception {
    return perform(withCsrf(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)));
  }

  public <B extends AbstractMockHttpServletRequestBuilder<B>> B withCsrf(B request) throws Exception {
    if (!cookies.containsKey("XSRF-TOKEN")) {
      get("/api/v1/me"); // the first visit gives the CSRF cookie
    }
    return request.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
  }

  /** Logs in through the simulated Google page, choosing a test account (admin, ravi, priya, unverified). */
  public MvcResult login(String account) throws Exception {
    return login(account, "/");
  }

  public MvcResult login(String account, String returnTo) throws Exception {
    get("/api/v1/auth/google?returnTo=" + returnTo);
    return perform(withCsrf(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/dev/google").param("choice", account)));
  }

  public String cookie(String name) {
    return cookies.get(name);
  }

  public List<String> setCookieHeaders() {
    return List.copyOf(setCookieHeaders);
  }

  /** The session ID in the database (the cookie holds it Base64 encoded). */
  public String sessionId() {
    String value = cookies.get(SESSION_COOKIE);
    return value == null ? null : new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
  }

  public void forgetCookies() {
    cookies.clear();
  }
}

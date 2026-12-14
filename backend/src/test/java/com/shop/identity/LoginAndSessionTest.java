package com.shop.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.TestClock;
import com.shop.identity.domain.LoginService;
import com.shop.shared.CurrentUser;
import java.time.Duration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Login, sessions, time limits, CSRF, returnTo, logout. */
@ShopTest
@AutoConfigureMockMvc
@Import(LoginAndSessionTest.RecentOnlyController.class)
class LoginAndSessionTest {

  /** Stands in for an action that needs a recent login. */
  @TestComponent
  @RestController
  static class RecentOnlyController {
    private final CurrentUser currentUser;

    RecentOnlyController(CurrentUser currentUser) {
      this.currentUser = currentUser;
    }

    @PostMapping("/api/v1/test/recent-only")
    String recentOnly() {
      currentUser.requireRecentLogin();
      return "ok";
    }
  }

  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired TestClock testClock;
  @Autowired LoginService loginService;

  @AfterEach
  void cleanUp() {
    testClock.reset();
    jdbcClient.sql("update identity.app_user set status = 'ACTIVE'").update();
  }

  private Browser browser() {
    return new Browser(mockMvc);
  }

  private static String json(MvcResult result, String path) throws Exception {
    Object value = JsonPath.read(result.getResponse().getContentAsString(), path);
    return value == null ? null : value.toString();
  }

  private int count(String sql) {
    return jdbcClient.sql(sql).query(Integer.class).single();
  }

  @Test
  void firstLoginCreatesAccountUserAndLoginMethodOnceThenReturns() throws Exception {
    Browser ravi = browser();
    MvcResult login = ravi.login("ravi", "/orders?page=2");
    assertThat(login.getResponse().getStatus()).isEqualTo(302);
    assertThat(login.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:3000/orders?page=2");

    MvcResult me = ravi.get("/api/v1/me");
    assertThat(json(me, "$.loggedIn")).isEqualTo("true");
    assertThat(json(me, "$.name")).isEqualTo("Ravi Kumar");
    assertThat(json(me, "$.email")).isEqualTo("ravi@example.com");
    assertThat(json(me, "$.role")).isEqualTo("CUSTOMER");

    browser().login("ravi");
    assertThat(count("""
        select count(*) from identity.login_method m join identity.app_user u on u.id = m.user_id
        join customer.account a on a.id = u.account_id where m.email = 'ravi@example.com' and a.source = 'WEBSITE'"""))
        .isEqualTo(1);
    assertThat(count("select count(*) from identity.app_user u join identity.login_method m on m.user_id = u.id"
        + " where m.email = 'ravi@example.com' and u.last_login_at is not null")).isEqualTo(1);
  }

  @Test
  void theSessionKeepsItsIdBetweenRequests() throws Exception {
    Browser b = browser();
    b.login("ravi");
    String id = b.sessionId();
    String csrf = b.cookie("XSRF-TOKEN");
    b.get("/api/v1/me");
    b.get("/api/v1/notifications");
    b.get("/api/v1/account");
    assertThat(b.sessionId()).isEqualTo(id);
    assertThat(b.cookie("XSRF-TOKEN")).isEqualTo(csrf);
    assertThat(count("select count(*) from spring_session where session_id = '" + id + "'")).isEqualTo(1);
  }

  @Test
  void visitorIsNotLoggedIn() throws Exception {
    assertThat(json(browser().get("/api/v1/me"), "$.loggedIn")).isEqualTo("false");
  }

  @Test
  void adminRoleOnlyForAVerifiedListedEmail() throws Exception {
    Browser admin = browser();
    admin.login("admin");
    assertThat(json(admin.get("/api/v1/me"), "$.role")).isEqualTo("ADMIN");

    Browser unverified = browser();
    unverified.login("unverified");
    assertThat(json(unverified.get("/api/v1/me"), "$.role")).isEqualTo("CUSTOMER");

    // The same Google person loses the admin role if Google no longer says the email is verified.
    var subject = jdbcClient.sql("select provider_subject from identity.login_method where email = 'admin@example.com'")
        .query(String.class).single();
    var result = loginService.login(new LoginService.GoogleIdentity(subject, "admin@example.com", false, "Admin"));
    assertThat(result).isInstanceOfSatisfying(LoginService.LoggedIn.class, in -> assertThat(in.role()).isEqualTo(UserRole.CUSTOMER));
    assertThat(count("select count(*) from identity.user_history where action = 'ROLE_CHANGED'")).isEqualTo(1);
    loginService.login(new LoginService.GoogleIdentity(subject, "admin@example.com", true, "Admin"));
  }

  @Test
  void blockedUserIsRefusedAndLosesTheSessionAtOnce() throws Exception {
    Browser priya = browser();
    priya.login("priya");
    assertThat(json(priya.get("/api/v1/me"), "$.loggedIn")).isEqualTo("true");
    String sessionId = priya.sessionId();

    jdbcClient.sql("update identity.app_user set status = 'BLOCKED' where id = (select user_id from identity.login_method"
        + " where email = 'priya@example.com')").update();
    assertThat(json(priya.get("/api/v1/me"), "$.loggedIn")).isEqualTo("false");
    assertThat(count("select count(*) from spring_session where session_id = '" + sessionId + "'")).isZero();

    MvcResult again = browser().login("priya");
    assertThat(again.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:3000/login?error=blocked");
  }

  @Test
  void cancelGoesBackToTheLoginPage() throws Exception {
    Browser b = browser();
    b.get("/api/v1/auth/google");
    MvcResult cancel = b.perform(b.withCsrf(post("/api/v1/dev/google").param("choice", "cancel")));
    assertThat(cancel.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:3000/login?error=cancelled");
  }

  @Test
  void anotherAccountCanBeTypedIn() throws Exception {
    Browser b = browser();
    b.get("/api/v1/auth/google");
    b.perform(b.withCsrf(post("/api/v1/dev/google").param("choice", "other")
        .param("name", "Meera Iyer").param("email", "Meera@Example.com")));
    MvcResult me = b.get("/api/v1/me");
    assertThat(json(me, "$.name")).isEqualTo("Meera Iyer");
    assertThat(json(me, "$.email")).isEqualTo("meera@example.com");

    MvcResult bad = b.perform(b.withCsrf(post("/api/v1/dev/google").param("choice", "other").param("name", "")
        .param("email", "nope")));
    assertThat(bad.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  void theTestLoginPageWorksAsAPlainForm() throws Exception {
    Browser b = browser();
    b.get("/api/v1/auth/google?returnTo=/cart");
    MvcResult page = b.get("/api/v1/dev/google");
    String html = page.getResponse().getContentAsString();
    assertThat(html).contains("<title>Test login</title>").contains("Ravi Kumar").contains("Use another account")
        .doesNotContainIgnoringCase("password\"").doesNotContain("google.com");
    Matcher token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(html);
    assertThat(token.find()).isTrue();
    MvcResult login = b.perform(post("/api/v1/dev/google").param("_csrf", token.group(1)).param("choice", "ravi"));
    assertThat(login.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:3000/cart");
  }

  @Test
  void unsafeReturnToIsRefused() throws Exception {
    for (String unsafe : List.of("https://evil.example", "//evil.example", "/\\evil.example", "javascript:alert(1)",
        "evil.example", "/a\nb", "/" + "a".repeat(500))) {
      MvcResult result = browser().perform(get("/api/v1/auth/google").param("returnTo", unsafe));
      assertThat(result.getResponse().getStatus()).as(unsafe).isEqualTo(400);
    }
    MvcResult safe = browser().perform(get("/api/v1/auth/google").param("returnTo", "/products?q=shirt"));
    assertThat(safe.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:3000/api/v1/dev/google");
  }

  @Test
  void loginStartsANewSessionWithASafeCookie() throws Exception {
    Browser b = browser();
    b.get("/api/v1/auth/google");
    String before = b.sessionId();
    assertThat(before).isNotNull();
    b.perform(b.withCsrf(post("/api/v1/dev/google").param("choice", "ravi")));
    assertThat(b.sessionId()).isNotNull().isNotEqualTo(before);
    assertThat(count("select count(*) from spring_session where session_id = '" + before + "'")).isZero();

    String cookie = b.setCookieHeaders().stream().filter(h -> h.startsWith("SHOP_SESSION=")).findFirst().orElseThrow();
    assertThat(cookie).contains("HttpOnly").contains("SameSite=Lax").contains("Path=/").contains("Max-Age=600")
        .doesNotContain("Secure"); // plain http on localhost
    // The session keeps only the user ID and login time; no Google tokens.
    assertThat(count("select count(*) from spring_session_attributes a join spring_session s"
        + " on s.primary_id = a.session_primary_id where s.session_id = '" + b.sessionId() + "'"
        + " and a.attribute_name not in ('shop.userId', 'shop.loginAt',"
        + " 'org.springframework.session.FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME')")).isZero();
  }

  @Test
  void changesNeedTheCsrfHeader() throws Exception {
    Browser b = browser();
    b.login("ravi");
    MvcResult without = b.perform(post("/api/v1/auth/logout"));
    assertThat(without.getResponse().getStatus()).isEqualTo(403);
    assertThat(json(without, "$.code")).isEqualTo("FORBIDDEN");
    MvcResult wrong = b.perform(post("/api/v1/auth/logout").header("X-XSRF-TOKEN", "not-the-token"));
    assertThat(wrong.getResponse().getStatus()).isEqualTo(403);
    assertThat(json(b.get("/api/v1/me"), "$.loggedIn")).isEqualTo("true");
  }

  @Test
  void logoutDeletesTheSessionAndTheCookie() throws Exception {
    Browser b = browser();
    b.login("ravi");
    String sessionId = b.sessionId();
    MvcResult logout = b.post("/api/v1/auth/logout");
    assertThat(logout.getResponse().getStatus()).isEqualTo(204);
    assertThat(b.cookie(Browser.SESSION_COOKIE)).isNull();
    assertThat(count("select count(*) from spring_session where session_id = '" + sessionId + "'")).isZero();
    assertThat(json(b.get("/api/v1/me"), "$.loggedIn")).isEqualTo("false");
    assertThat(b.post("/api/v1/auth/logout").getResponse().getStatus()).isEqualTo(401);
  }

  @Test
  void logoutOfAllDevicesEndsEverySessionOfTheUserOnly() throws Exception {
    Browser phone = browser();
    Browser laptop = browser();
    Browser priya = browser();
    phone.login("ravi");
    laptop.login("ravi");
    priya.login("priya");
    assertThat(laptop.post("/api/v1/auth/logout-all").getResponse().getStatus()).isEqualTo(204);
    assertThat(json(phone.get("/api/v1/me"), "$.loggedIn")).isEqualTo("false");
    assertThat(json(laptop.get("/api/v1/me"), "$.loggedIn")).isEqualTo("false");
    assertThat(json(priya.get("/api/v1/me"), "$.loggedIn")).isEqualTo("true");
  }

  @Test
  void idleLimitEndsTheSession() throws Exception {
    Browser b = browser();
    b.login("ravi");
    // Pretend the last activity was 3 minutes ago; the test idle limit is 2 minutes.
    long past = System.currentTimeMillis() - Duration.ofMinutes(3).toMillis();
    jdbcClient.sql("update spring_session set last_access_time = :t, expiry_time = :t + max_inactive_interval * 1000"
        + " where session_id = :id").param("t", past).param("id", b.sessionId()).update();
    assertThat(json(b.get("/api/v1/me"), "$.loggedIn")).isEqualTo("false");
  }

  @Test
  void maximumLifeEndsTheSessionEvenWhenActive() throws Exception {
    Browser b = browser();
    b.login("ravi");
    testClock.advance(Duration.ofMinutes(9));
    assertThat(json(b.get("/api/v1/me"), "$.loggedIn")).isEqualTo("true");
    testClock.advance(Duration.ofMinutes(2)); // 11 minutes after login; the test maximum is 10
    assertThat(json(b.get("/api/v1/me"), "$.loggedIn")).isEqualTo("false");
  }

  @Test
  void activityIsSavedAtMostOncePerIntervalAndNotByNotificationRequests() throws Exception {
    Browser b = browser();
    b.login("ravi");
    String id = b.sessionId();
    long twentySecondsAgo = System.currentTimeMillis() - 20_000;
    jdbcClient.sql("update spring_session set last_access_time = :t where session_id = :id")
        .param("t", twentySecondsAgo).param("id", id).update();

    b.get("/api/v1/notifications"); // does not count as activity
    assertThat(lastAccess(id)).isEqualTo(twentySecondsAgo);

    b.get("/api/v1/me"); // counts, and 15 seconds have passed
    long saved = lastAccess(id);
    assertThat(saved).isGreaterThan(twentySecondsAgo);

    b.get("/api/v1/me"); // counts, but too soon to save again
    assertThat(lastAccess(id)).isEqualTo(saved);
  }

  private long lastAccess(String sessionId) {
    return jdbcClient.sql("select last_access_time from spring_session where session_id = :id")
        .param("id", sessionId).query(Long.class).single();
  }

  @Test
  void recentLoginIsNeededForMarkedActions() throws Exception {
    Browser b = browser();
    b.login("ravi");
    assertThat(b.post("/api/v1/test/recent-only").getResponse().getStatus()).isEqualTo(200);
    testClock.advance(Duration.ofMinutes(6)); // the test limit is 5 minutes
    MvcResult old = b.post("/api/v1/test/recent-only");
    assertThat(old.getResponse().getStatus()).isEqualTo(403);
    assertThat(json(old, "$.code")).isEqualTo("RECENT_LOGIN_REQUIRED");
  }

  @Test
  void onlyAdminsReachAdminPaths() throws Exception {
    MvcResult visitor = browser().get("/api/v1/admin/anything");
    assertThat(visitor.getResponse().getStatus()).isEqualTo(401);
    assertThat(json(visitor, "$.code")).isEqualTo("LOGIN_REQUIRED");

    Browser ravi = browser();
    ravi.login("ravi");
    MvcResult customer = ravi.get("/api/v1/admin/anything");
    assertThat(customer.getResponse().getStatus()).isEqualTo(403);
    assertThat(json(customer, "$.code")).isEqualTo("FORBIDDEN");

    Browser admin = browser();
    admin.login("admin");
    assertThat(admin.get("/api/v1/admin/anything").getResponse().getStatus()).isEqualTo(404); // allowed, not built yet
  }

  @Test
  void protectedPathsNeedLogin() throws Exception {
    MvcResult visitor = browser().get("/api/v1/account");
    assertThat(visitor.getResponse().getStatus()).isEqualTo(401);
    assertThat(visitor.getResponse().getContentType()).startsWith("application/problem+json");
    assertThat(visitor.getResponse().getHeader("Cache-Control")).isEqualTo("no-store");
  }
}

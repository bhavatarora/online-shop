package com.shop.identity.web;

import com.shop.identity.domain.LoginService.GoogleIdentity;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/**
 * Simulated Google login, only with {@code shop.login.provider = simulator}, which the application
 * allows only locally. Clearly titled "Test login", no Google logo, never asks for a password. The chosen name and
 * email, and a permanent ID made from the email, go to the same login as real Google.
 */
@RestController
@RequestMapping("/api/v1/dev/google")
@ConditionalOnProperty(name = "shop.login.provider", havingValue = "simulator")
@Hidden
class DevGoogleController {

  record TestAccount(String key, String name, String email, boolean verified, String note) {}

  static final List<TestAccount> ACCOUNTS = List.of(
      new TestAccount("admin", "Admin", "admin@example.com", true, "admin"),
      new TestAccount("ravi", "Ravi Kumar", "ravi@example.com", true, "customer"),
      new TestAccount("priya", "Priya Sharma", "priya@example.com", true, "customer"),
      new TestAccount("unverified", "Unverified Tester", "unverified@example.com", false, "email not verified"));

  private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

  private final LoginFlow loginFlow;

  DevGoogleController(LoginFlow loginFlow) {
    this.loginFlow = loginFlow;
  }

  @GetMapping(produces = MediaType.TEXT_HTML_VALUE)
  ResponseEntity<String> page(HttpServletRequest request) {
    return html(200, request, null);
  }

  @PostMapping(produces = MediaType.TEXT_HTML_VALUE)
  ResponseEntity<String> choose(
      @RequestParam String choice,
      @RequestParam(required = false) String name,
      @RequestParam(required = false) String email,
      HttpServletRequest request,
      HttpServletResponse response)
      throws IOException {
    if (choice.equals("cancel")) {
      loginFlow.fail(response, LoginFlow.Failure.CANCELLED);
      return null;
    }
    GoogleIdentity identity;
    if (choice.equals("other")) {
      String n = name == null ? "" : name.trim();
      String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
      if (n.isEmpty() || n.length() > 100 || e.length() > 254 || !EMAIL.matcher(e).matches()) {
        return html(400, request, "Enter a name (up to 100 characters) and a valid email address.");
      }
      identity = new GoogleIdentity(subjectFor(e), e, true, n);
    } else {
      TestAccount account = ACCOUNTS.stream().filter(a -> a.key().equals(choice)).findFirst().orElse(null);
      if (account == null) {
        return html(400, request, "Choose one of the test accounts.");
      }
      identity = new GoogleIdentity(subjectFor(account.email()), account.email(), account.verified(), account.name());
    }
    loginFlow.complete(request, response, identity);
    return null;
  }

  /** A permanent ID made from the email, like Google's "sub". */
  static String subjectFor(String email) {
    try {
      byte[] hash = MessageDigest.getInstance("SHA-256").digest(email.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
      return "sim-" + HexFormat.of().formatHex(hash, 0, 20);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static ResponseEntity<String> html(int status, HttpServletRequest request, String error) {
    CsrfToken csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
    String hidden = csrf == null ? ""
        : "<input type=\"hidden\" name=\"" + esc(csrf.getParameterName()) + "\" value=\"" + esc(csrf.getToken()) + "\">";
    StringBuilder accounts = new StringBuilder();
    for (TestAccount a : ACCOUNTS) {
      accounts.append("<li><form method=\"post\">").append(hidden)
          .append("<button name=\"choice\" value=\"").append(esc(a.key())).append("\">")
          .append("<strong>").append(esc(a.name())).append("</strong><span>")
          .append(esc(a.email())).append(" · ").append(esc(a.note())).append("</span></button></form></li>");
    }
    String body = """
        <!doctype html>
        <html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Test login</title><link rel="icon" href="/icon.svg">
        <style>
          body{font:16px/1.5 system-ui,sans-serif;color:#17211f;background:#f6f8f7;margin:0;padding:24px 16px}
          main{max-width:420px;margin:auto;background:#fff;border:1px solid #dde3e1;border-radius:8px;padding:24px}
          h1{font-size:24px;margin:0 0 4px} p{color:#5b6764;margin:0 0 16px}
          ul{list-style:none;padding:0;margin:0 0 16px} li{margin:0 0 8px}
          button{width:100%%;min-height:44px;text-align:left;border:1px solid #dde3e1;border-radius:8px;background:#fff;
            padding:8px 12px;font:inherit;cursor:pointer} button:hover{border-color:#0f5b4f}
          button span{display:block;color:#5b6764;font-size:14px}
          label{display:block;font-size:14px;margin:8px 0 4px} input[type=text],input[type=email]{width:100%%;
            box-sizing:border-box;min-height:44px;border:1px solid #dde3e1;border-radius:8px;padding:0 12px;font:inherit}
          .main{background:#0f5b4f;color:#fff;text-align:center;margin-top:12px;border:0}
          .cancel{border:0;color:#b3261e;text-align:center} .error{color:#b3261e} fieldset{border:0;padding:0;margin:0}
        </style></head><body><main>
        <h1>Test login</h1>
        <p>This is a test page for the shop on this computer, in place of Google. No password is needed.</p>
        %s
        <ul>%s</ul>
        <form method="post"><fieldset><legend><strong>Use another account</strong></legend>%s
          <label for="name">Name</label><input id="name" type="text" name="name" maxlength="100" required>
          <label for="email">Email</label><input id="email" type="email" name="email" maxlength="254" required>
          <button class="main" name="choice" value="other">Continue</button></fieldset></form>
        <form method="post">%s<button class="cancel" name="choice" value="cancel" formnovalidate>Cancel</button></form>
        </main></body></html>
        """.formatted(error == null ? "" : "<p class=\"error\" role=\"alert\">" + esc(error) + "</p>", accounts, hidden, hidden);
    return ResponseEntity.status(status).contentType(MediaType.TEXT_HTML).body(body);
  }

  private static String esc(String s) {
    return HtmlUtils.htmlEscape(s);
  }
}

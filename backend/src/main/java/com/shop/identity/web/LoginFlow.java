package com.shop.identity.web;

import com.shop.identity.domain.LoginService;
import com.shop.identity.session.Sessions;
import com.shop.shared.ShopProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;

/**
 * The end of every login, real or simulated (LLD section 6, steps 3 to 6): find or create the user, start a new
 * session and go back to returnTo. If the customer cancels, is blocked or login fails: /login?error=.
 */
@Component
class LoginFlow {

  enum Failure { CANCELLED, BLOCKED, FAILED }

  private final LoginService logins;
  private final Sessions sessions;
  private final ShopProperties shop;

  LoginFlow(LoginService logins, Sessions sessions, ShopProperties shop) {
    this.logins = logins;
    this.sessions = sessions;
    this.shop = shop;
  }

  void complete(HttpServletRequest request, HttpServletResponse response, LoginService.GoogleIdentity identity)
      throws IOException {
    LoginService.Result result = logins.login(identity);
    if (result instanceof LoginService.LoggedIn in) {
      String returnTo = sessions.start(request, in.userId(), in.role());
      response.sendRedirect(shop.siteUrl(returnTo));
    } else {
      sessions.end(request);
      fail(response, Failure.BLOCKED);
    }
  }

  void fail(HttpServletResponse response, Failure failure) throws IOException {
    response.sendRedirect(shop.siteUrl("/login?error=" + failure.name().toLowerCase()));
  }
}

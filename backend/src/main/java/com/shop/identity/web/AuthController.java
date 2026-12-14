package com.shop.identity.web;

import com.shop.customer.CustomerApi;
import com.shop.identity.session.Sessions;
import com.shop.shared.ApiException;
import com.shop.shared.CurrentUser;
import com.shop.shared.ErrorCode;
import com.shop.shared.LoggedInUser;
import com.shop.shared.ShopProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** LLD section 8: login, logout and who is logged in. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Login")
class AuthController {

  private final Sessions sessions;
  private final CustomerApi customers;
  private final ShopProperties shop;

  AuthController(Sessions sessions, CustomerApi customers, ShopProperties shop) {
    this.sessions = sessions;
    this.customers = customers;
    this.shop = shop;
  }

  enum Role { CUSTOMER, ADMIN }

  /** { loggedIn: false } or { loggedIn: true, name, email, role }. */
  record Me(
      boolean loggedIn,
      @Schema(types = {"string", "null"}) String name,
      @Schema(types = {"string", "null"}) String email,
      @Schema(types = {"string", "null"}) Role role) {}

  @GetMapping("/me")
  @Operation(summary = "Who is logged in; the UI keeps no login data of its own")
  @Transactional(readOnly = true)
  public Me me() {
    return CurrentUser.get()
        .flatMap(user -> customers.find(user.accountId())
            .map(a -> new Me(true, a.name(), a.email(), user.admin() ? Role.ADMIN : Role.CUSTOMER)))
        .orElse(new Me(false, null, null, null));
  }

  /**
   * Step 1: remember returnTo (a path on our site) and go to Google, or to the simulated Google page locally.
   */
  @GetMapping("/auth/google")
  @Operation(summary = "Start the Google login; returns to the given path afterwards")
  public void startGoogleLogin(
      @RequestParam(required = false) String returnTo, HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    String path = ReturnTo.check(returnTo);
    if (path == null) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "returnTo must be a path on this site");
    }
    sessions.rememberReturnTo(request, path);
    String next = shop.login().provider() == ShopProperties.LoginProvider.SIMULATOR
        ? "/api/v1/dev/google"
        : "/api/v1/auth/oauth2/google";
    response.sendRedirect(shop.siteUrl(next));
  }

  @PostMapping("/auth/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Log out: deletes this session and its cookie")
  public void logout(HttpServletRequest request) {
    CurrentUser.require();
    sessions.end(request);
  }

  @PostMapping("/auth/logout-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Log out of all devices: deletes every session of this user")
  public void logoutAll(HttpServletRequest request) {
    LoggedInUser user = CurrentUser.require();
    sessions.endAll(request, user.userId());
  }
}

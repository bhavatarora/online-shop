package com.shop.shared;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Who is making the current request. Any module may use it; the identity module fills it from the session on every
 * request, after checking the time limits and the user's status.
 */
@Component
public class CurrentUser {

  private final Duration recentLogin;
  private final Clock clock;

  public CurrentUser(ShopProperties shop, Clock clock) {
    this.recentLogin = shop.session().recentLogin();
    this.clock = clock;
  }

  public static Optional<LoggedInUser> get() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null && auth.getPrincipal() instanceof LoggedInUser user ? Optional.of(user) : Optional.empty();
  }

  /** The logged-in user, or 401 LOGIN_REQUIRED. */
  public static LoggedInUser require() {
    return get().orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
  }

  /**
   * For actions marked [recent] (LLD section 6): the login must be at most 10 minutes old (5 locally). Otherwise
   * 403 RECENT_LOGIN_REQUIRED, and the UI sends the user through Google again.
   */
  public LoggedInUser requireRecentLogin() {
    LoggedInUser user = require();
    if (user.loginAt().plus(recentLogin).isBefore(clock.instant())) {
      throw new ApiException(ErrorCode.RECENT_LOGIN_REQUIRED);
    }
    return user;
  }
}

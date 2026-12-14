package com.shop.shared;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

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

  public static LoggedInUser require() {
    return get().orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
  }

  /** 403 RECENT_LOGIN_REQUIRED makes the UI send the user through Google again. */
  public LoggedInUser requireRecentLogin() {
    LoggedInUser user = require();
    if (user.loginAt().plus(recentLogin).isBefore(clock.instant())) {
      throw new ApiException(ErrorCode.RECENT_LOGIN_REQUIRED);
    }
    return user;
  }
}

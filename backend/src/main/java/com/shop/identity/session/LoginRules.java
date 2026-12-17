package com.shop.identity.session;

import com.shop.identity.UserRole;
import com.shop.identity.UserStatus;
import com.shop.identity.data.AppUserRepository;
import com.shop.shared.LoggedInUser;
import com.shop.shared.ShopProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Whether a login still counts: the user exists and is active, and the login is not older than the maximum for their
 * role. Each request and each open live update ask the same rules, so they can never disagree.
 */
final class LoginRules {

  private final AppUserRepository appUserRepository;
  private final ShopProperties shopProperties;
  private final Clock clock;

  LoginRules(AppUserRepository appUserRepository, ShopProperties shopProperties, Clock clock) {
    this.appUserRepository = appUserRepository;
    this.shopProperties = shopProperties;
    this.clock = clock;
  }

  /** The user as the request sees them, or null if the login no longer counts. */
  LoggedInUser check(UUID userId, Instant loginAt) {
    var state = appUserRepository.state(userId).orElse(null);
    if (state == null || loginAt == null || !UserStatus.ACTIVE.name().equals(state.getStatus())) {
      return null;
    }
    boolean admin = UserRole.ADMIN.name().equals(state.getRole());
    if (clock.instant().isAfter(loginAt.plus(shopProperties.session().max(admin)))) {
      return null;
    }
    return new LoggedInUser(userId, state.getAccountId(), admin, loginAt);
  }
}

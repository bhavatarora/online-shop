package com.shop.identity.session;

import com.shop.identity.UserRole;
import com.shop.identity.UserStatus;
import com.shop.identity.data.AppUserRepository;
import com.shop.shared.SessionValidity;
import com.shop.shared.ShopProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The same checks as each request makes, for a session that is only looked at, never touched. */
@Component
class SessionCheck implements SessionValidity {

  private final ShopSessionRepository shopSessionRepository;
  private final AppUserRepository appUserRepository;
  private final ShopProperties shopProperties;
  private final Clock clock;

  SessionCheck(
      ShopSessionRepository shopSessionRepository, AppUserRepository appUserRepository, ShopProperties shopProperties,
      Clock clock) {
    this.shopSessionRepository = shopSessionRepository;
    this.appUserRepository = appUserRepository;
    this.shopProperties = shopProperties;
    this.clock = clock;
  }

  @Override
  public boolean isValid(String sessionId) {
    var session = sessionId == null ? null : shopSessionRepository.findById(sessionId);
    if (session == null || session.isExpired()
        || !(session.getAttribute(Sessions.USER_ID) instanceof String userId)
        || !(session.getAttribute(Sessions.LOGIN_AT) instanceof Long loginMillis)) {
      return false;
    }
    var state = appUserRepository.state(UUID.fromString(userId)).orElse(null);
    if (state == null || !UserStatus.ACTIVE.name().equals(state.getStatus())) {
      return false;
    }
    boolean admin = UserRole.ADMIN.name().equals(state.getRole());
    return !clock.instant().isAfter(Instant.ofEpochMilli(loginMillis).plus(shopProperties.session().max(admin)));
  }
}

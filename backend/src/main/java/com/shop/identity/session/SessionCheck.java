package com.shop.identity.session;

import com.shop.identity.data.AppUserRepository;
import com.shop.shared.SessionValidity;
import com.shop.shared.ShopProperties;
import com.shop.shared.TenantContext;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The same checks as each request makes, for a session that is only looked at, never touched. */
@Component
class SessionCheck implements SessionValidity {

  private final ShopSessionRepository shopSessionRepository;
  private final LoginRules loginRules;

  SessionCheck(
      ShopSessionRepository shopSessionRepository, AppUserRepository appUserRepository, ShopProperties shopProperties,
      Clock clock) {
    this.shopSessionRepository = shopSessionRepository;
    this.loginRules = new LoginRules(appUserRepository, shopProperties, clock);
  }

  @Override
  public boolean isValid(String sessionId) {
    var session = sessionId == null ? null : shopSessionRepository.findById(sessionId);
    if (session == null || session.isExpired()
        || !(session.getAttribute(Sessions.USER_ID) instanceof String userId)
        || !(session.getAttribute(Sessions.LOGIN_AT) instanceof Long loginMillis)) {
      return false;
    }
    String tenantId = session.getAttribute(Sessions.TENANT_ID) instanceof String id
        ? id : TenantContext.DEFAULT_TENANT_ID.toString();
    if (!tenantId.equals(TenantContext.requireId().toString())) {
      return false;
    }
    return loginRules.check(UUID.fromString(userId), Instant.ofEpochMilli(loginMillis)) != null;
  }
}

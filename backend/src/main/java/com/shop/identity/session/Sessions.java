package com.shop.identity.session;

import com.shop.identity.UserRole;
import com.shop.shared.ShopProperties;
import com.shop.shared.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;

/** Google's tokens are never kept in the session. */
@Component
public class Sessions {

  static final String USER_ID = "shop.userId";
  static final String LOGIN_AT = "shop.loginAt";
  static final String TENANT_ID = "shop.tenantId";
  static final String RETURN_TO = "shop.returnTo";

  private final ShopSessionRepository shopSessionRepository;
  private final ShopProperties shopProperties;
  private final Clock clock;

  Sessions(ShopSessionRepository shopSessionRepository, ShopProperties shopProperties, Clock clock) {
    this.shopSessionRepository = shopSessionRepository;
    this.shopProperties = shopProperties;
    this.clock = clock;
  }

  public void rememberReturnTo(HttpServletRequest request, String returnTo) {
    request.getSession(true).setAttribute(RETURN_TO, returnTo);
  }

  /** Always a new session ID, so a session from before the login cannot be taken over. */
  public String start(HttpServletRequest request, UUID userId, UserRole role) {
    String returnTo = "/";
    HttpSession old = request.getSession(false);
    if (old != null) {
      if (old.getAttribute(RETURN_TO) instanceof String saved) {
        returnTo = saved;
      }
      old.invalidate();
    }
    boolean admin = role == UserRole.ADMIN;
    HttpSession session = request.getSession(true);
    session.setAttribute(USER_ID, userId.toString());
    session.setAttribute(LOGIN_AT, clock.millis());
    session.setAttribute(TENANT_ID, TenantContext.requireId().toString());
    session.setAttribute(FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME, userId.toString());
    session.setMaxInactiveInterval(seconds(shopProperties.session().idle(admin)));
    request.setAttribute(SessionConfig.COOKIE_MAX_AGE, seconds(shopProperties.session().max(admin)));
    return returnTo;
  }

  public void end(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
  }

  public void endAll(HttpServletRequest request, UUID userId) {
    endAllOf(userId);
    end(request);
  }

  public void endAllOf(UUID userId) {
    shopSessionRepository.findByPrincipalName(userId.toString()).keySet().forEach(shopSessionRepository::deleteById);
  }

  static int seconds(Duration duration) {
    return (int) Math.min(Integer.MAX_VALUE, duration.toSeconds());
  }

  static Instant loginAt(HttpSession session) {
    return session.getAttribute(LOGIN_AT) instanceof Long millis ? Instant.ofEpochMilli(millis) : null;
  }
}

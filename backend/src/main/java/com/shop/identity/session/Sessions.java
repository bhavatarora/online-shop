package com.shop.identity.session;

import com.shop.identity.UserRole;
import com.shop.shared.ShopProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;

/**
 * Starting and ending sessions (login and logout). A session stores the user ID, the login
 * time and the last activity; Google's tokens are never kept.
 */
@Component
public class Sessions {

  static final String USER_ID = "shop.userId";
  static final String LOGIN_AT = "shop.loginAt";
  static final String RETURN_TO = "shop.returnTo";

  private final ShopSessionRepository shopSessionRepository;
  private final ShopProperties shopProperties;
  private final Clock clock;

  Sessions(ShopSessionRepository shopSessionRepository, ShopProperties shopProperties, Clock clock) {
    this.shopSessionRepository = shopSessionRepository;
    this.shopProperties = shopProperties;
    this.clock = clock;
  }

  /** Remembers where to go after login, in a short pre-login session. */
  public void rememberReturnTo(HttpServletRequest request, String returnTo) {
    request.getSession(true).setAttribute(RETURN_TO, returnTo);
  }

  /**
   * Replaces any existing session with a new one (new ID) for this user, and returns the path to go back to.
   */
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
    session.setAttribute(FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME, userId.toString());
    session.setMaxInactiveInterval(seconds(shopProperties.session().idle(admin)));
    request.setAttribute(SessionConfig.COOKIE_MAX_AGE, seconds(shopProperties.session().max(admin)));
    return returnTo;
  }

  /** Logout: deletes the session row and the cookie. */
  public void end(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
  }

  /** "Log out of all devices": deletes every session of the user. */
  public void endAll(HttpServletRequest request, UUID userId) {
    endAllOf(userId);
    end(request);
  }

  /** Deletes every session of the user, from anywhere (used when an admin blocks someone). */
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

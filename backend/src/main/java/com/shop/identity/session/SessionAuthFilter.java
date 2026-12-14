package com.shop.identity.session;

import com.shop.identity.UserRole;
import com.shop.identity.UserStatus;
import com.shop.identity.data.AppUserRepository;
import com.shop.shared.LoggedInUser;
import com.shop.shared.ShopProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * On every request: checks the maximum life and the current user status (the idle limit is the session's
 * own), then makes the user known for this request. A blocked or deleted user's session is deleted at once.
 * Not a Spring bean on its own: it runs inside the security filter chain.
 */
public class SessionAuthFilter extends OncePerRequestFilter {

  private final AppUserRepository appUserRepository;
  private final ShopProperties shopProperties;
  private final Clock clock;

  public SessionAuthFilter(AppUserRepository appUserRepository, ShopProperties shopProperties, Clock clock) {
    this.appUserRepository = appUserRepository;
    this.shopProperties = shopProperties;
    this.clock = clock;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    HttpSession session = request.getSession(false);
    if (session != null && session.getAttribute(Sessions.USER_ID) instanceof String id) {
      LoggedInUser user = check(session, UUID.fromString(id));
      if (user == null) {
        session.invalidate();
      } else {
        String authority = user.admin() ? "ROLE_ADMIN" : "ROLE_CUSTOMER";
        var auth = UsernamePasswordAuthenticationToken.authenticated(
            user, null, List.of(new SimpleGrantedAuthority(authority)));
        SecurityContextHolder.getContext().setAuthentication(auth);
      }
    }
    chain.doFilter(request, response);
  }

  private LoggedInUser check(HttpSession session, UUID userId) {
    var state = appUserRepository.state(userId).orElse(null);
    Instant loginAt = Sessions.loginAt(session);
    if (state == null || loginAt == null || !UserStatus.ACTIVE.name().equals(state.getStatus())) {
      return null;
    }
    boolean admin = UserRole.ADMIN.name().equals(state.getRole());
    if (clock.instant().isAfter(loginAt.plus(shopProperties.session().max(admin)))) {
      return null;
    }
    int idle = Sessions.seconds(shopProperties.session().idle(admin));
    if (session.getMaxInactiveInterval() != idle) {
      session.setMaxInactiveInterval(idle); // the role changed since login
    }
    return new LoggedInUser(userId, state.getAccountId(), admin, loginAt);
  }
}

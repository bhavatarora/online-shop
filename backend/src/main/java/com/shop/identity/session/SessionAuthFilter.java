package com.shop.identity.session;

import com.shop.identity.data.AppUserRepository;
import com.shop.shared.LoggedInUser;
import com.shop.shared.ShopProperties;
import com.shop.shared.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The idle limit is the session's own; this checks the maximum life and the user's current status. A blocked or
 * deleted user's session is deleted at once. Not a Spring bean on its own: it runs inside the security filter chain.
 */
public class SessionAuthFilter extends OncePerRequestFilter {

  private final LoginRules loginRules;
  private final ShopProperties shopProperties;

  public SessionAuthFilter(AppUserRepository appUserRepository, ShopProperties shopProperties, Clock clock) {
    this.loginRules = new LoginRules(appUserRepository, shopProperties, clock);
    this.shopProperties = shopProperties;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    HttpSession session = request.getSession(false);
    if (session != null && session.getAttribute(Sessions.USER_ID) instanceof String id) {
      if (!belongsToCurrentTenant(session)) {
        session.invalidate();
        chain.doFilter(request, response);
        return;
      }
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

  private static boolean belongsToCurrentTenant(HttpSession session) {
    String tenantId = session.getAttribute(Sessions.TENANT_ID) instanceof String id
        ? id : TenantContext.DEFAULT_TENANT_ID.toString();
    return tenantId.equals(TenantContext.requireId().toString());
  }

  private LoggedInUser check(HttpSession session, UUID userId) {
    LoggedInUser user = loginRules.check(userId, Sessions.loginAt(session));
    if (user == null) {
      return null;
    }
    int idle = Sessions.seconds(shopProperties.session().idle(user.admin()));
    if (session.getMaxInactiveInterval() != idle) {
      session.setMaxInactiveInterval(idle); // the role changed since login
    }
    return user;
  }
}

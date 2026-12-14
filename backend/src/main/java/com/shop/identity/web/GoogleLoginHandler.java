package com.shop.identity.web;

import com.shop.identity.domain.LoginService.GoogleIdentity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/**
 * Real Google login (LLD section 6, step 2): Spring Security has verified Google's answer; this hands the person to
 * the same login as the simulator. Used only with {@code shop.login.provider = google}.
 */
class GoogleLoginHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

  private static final Logger log = LoggerFactory.getLogger(GoogleLoginHandler.class);

  private final LoginFlow flow;

  GoogleLoginHandler(LoginFlow flow) {
    this.flow = flow;
  }

  @Override
  public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication auth)
      throws IOException {
    if (!(auth.getPrincipal() instanceof OidcUser google) || google.getEmail() == null) {
      flow.fail(response, LoginFlow.Failure.FAILED);
      return;
    }
    boolean verified = Boolean.TRUE.equals(google.getEmailVerified());
    String name = google.getFullName() != null ? google.getFullName() : google.getEmail();
    flow.complete(request, response, new GoogleIdentity(google.getSubject(), google.getEmail(), verified, name));
  }

  @Override
  public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
      throws IOException {
    boolean cancelled = e instanceof OAuth2AuthenticationException oauth
        && "access_denied".equals(oauth.getError().getErrorCode());
    if (!cancelled) {
      log.warn("Google login failed: {}", e.getMessage());
    }
    flow.fail(response, cancelled ? LoginFlow.Failure.CANCELLED : LoginFlow.Failure.FAILED);
  }
}

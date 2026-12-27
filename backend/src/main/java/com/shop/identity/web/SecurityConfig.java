package com.shop.identity.web;

import com.shop.identity.data.AppUserRepository;
import com.shop.identity.session.SessionAuthFilter;
import com.shop.shared.ApiErrorWriter;
import com.shop.shared.ErrorCode;
import com.shop.shared.ShopProperties;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The login is kept in our own session (see SessionAuthFilter), not by Spring Security. The payment webhook is exempt
 * from CSRF because the payment provider calls it, not a browser.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
class SecurityConfig {

  /** Public endpoints, including ones not built yet. */
  static final String[] PUBLIC_GET = {
    "/api/v1/home", "/api/v1/products", "/api/v1/products/*", "/api/v1/product-urls", "/api/v1/media/**",
    "/api/v1/shop-info", "/api/v1/me", "/api/v1/auth/google", "/api/v1/auth/oauth2/**", "/api/v1/auth/*/callback",
    "/api/v1/dev/**", "/api/v1/openapi", "/api/v1/openapi/**", "/api/v1/swagger-ui", "/api/v1/swagger-ui/**",
    "/api/v1/swagger-ui.html"
  };

  static final String[] PUBLIC_POST = {"/api/v1/cart/preview", "/api/v1/payments/webhook/**", "/api/v1/dev/**"};

  static final String WEBHOOK = "/api/v1/payments/webhook/**";

  @Bean
  SecurityFilterChain apiSecurity(
      HttpSecurity http, AppUserRepository appUserRepository, ShopProperties shopProperties, Clock clock,
      LoginFlow loginFlow, ObjectProvider<ClientRegistrationRepository> clientRegistrations) throws Exception {
    http
        .securityContext(c -> c.securityContextRepository(new RequestAttributeSecurityContextRepository()))
        // No session settings here on purpose: Spring Security keeps no login in the session (our own login gives
        // every session a new ID in Sessions.start), and a session policy would make it change the session ID on
        // every request (see LoginAndSessionTest.theSessionKeepsItsIdBetweenRequests).
        .requestCache(c -> c.disable())
        .formLogin(f -> f.disable())
        .httpBasic(b -> b.disable())
        .logout(l -> l.disable())
        .anonymous(a -> {})
        .csrf(c -> c.spa().ignoringRequestMatchers(WEBHOOK))
        .headers(h -> h.cacheControl(cc -> cc.disable()))
        .addFilterAfter(new SessionAuthFilter(appUserRepository, shopProperties, clock), SecurityContextHolderFilter.class)
        .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
        .authorizeHttpRequests(a -> a
            // A live update that ends comes back through the filters once more; it was authorised when it opened, and
            // the login check of each request does not run again for this second pass.
            .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
            .requestMatchers(HttpMethod.GET, PUBLIC_GET).permitAll()
            .requestMatchers(HttpMethod.POST, PUBLIC_POST).permitAll()
            .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
            .requestMatchers("/api/**").authenticated()
            .anyRequest().permitAll())
        .exceptionHandling(e -> e
            .authenticationEntryPoint((req, res, ex) -> ApiErrorWriter.write(res, ErrorCode.LOGIN_REQUIRED))
            .accessDeniedHandler((req, res, ex) -> ApiErrorWriter.write(res, ErrorCode.FORBIDDEN)));

    if (shopProperties.login().provider() == ShopProperties.LoginProvider.GOOGLE) {
      GoogleLoginHandler googleLoginHandler = new GoogleLoginHandler(loginFlow);
      var authorizationRequestResolver = new DefaultOAuth2AuthorizationRequestResolver(
          clientRegistrations.getObject(), "/api/v1/auth/oauth2");
      // Google must return to the tenant's own website, not the deployment's default address.
      authorizationRequestResolver.setAuthorizationRequestCustomizer(builder ->
          builder.redirectUri(shopProperties.siteUrl("/api/v1/auth/google/callback")));
      http.oauth2Login(o -> o
          .authorizationEndpoint(a -> a.baseUri("/api/v1/auth/oauth2")
              .authorizationRequestResolver(authorizationRequestResolver))
          .redirectionEndpoint(r -> r.baseUri("/api/v1/auth/*/callback"))
          .successHandler(googleLoginHandler)
          .failureHandler(googleLoginHandler));
    }
    return http.build();
  }

  /** Sends the XSRF-TOKEN cookie to the browser on its first visit, so the UI can copy it into the header. */
  static final class CsrfCookieFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
        token.getToken();
      }
      chain.doFilter(request, response);
    }
  }
}

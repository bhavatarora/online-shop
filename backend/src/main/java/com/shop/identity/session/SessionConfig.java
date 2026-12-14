package com.shop.identity.session;

import com.shop.shared.ShopProperties;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.session.FlushMode;
import org.springframework.session.SaveMode;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.session.web.http.CookieHttpSessionIdResolver;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.session.web.http.SessionRepositoryFilter;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sessions in PostgreSQL through Spring Session JDBC. The cookie {@code SHOP_SESSION} holds only the
 * random session ID: HttpOnly, SameSite=Lax, Secure in production, kept for the maximum life of the session.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SessionConfig {

  static final String COOKIE_NAME = "SHOP_SESSION";
  /** Set at login: how long the browser keeps the cookie, in seconds (the role's maximum life). */
  static final String COOKIE_MAX_AGE = SessionConfig.class.getName() + ".cookieMaxAge";

  private final ShopSessionRepository shopSessionRepository;

  SessionConfig(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate, ShopProperties shopProperties) {
    JdbcIndexedSessionRepository store = new JdbcIndexedSessionRepository(jdbcTemplate, transactionTemplate);
    store.setDefaultMaxInactiveInterval(shopProperties.session().customerIdle());
    store.setFlushMode(FlushMode.ON_SAVE);
    store.setSaveMode(SaveMode.ON_SET_ATTRIBUTE);
    this.shopSessionRepository = new ShopSessionRepository(store, shopProperties.session().activitySaveInterval());
  }

  @Bean
  ShopSessionRepository shopSessionRepository() {
    return shopSessionRepository;
  }

  @Bean
  FilterRegistrationBean<Filter> shopSessionFilter(ShopProperties shopProperties) {
    SessionRepositoryFilter<ShopSessionRepository.ShopSession> sessions = new SessionRepositoryFilter<>(shopSessionRepository);
    CookieHttpSessionIdResolver resolver = new CookieHttpSessionIdResolver();
    resolver.setCookieSerializer(cookieSerializer(shopProperties));
    sessions.setHttpSessionIdResolver(resolver);

    Filter filter = (request, response, chain) -> {
      String path = ((HttpServletRequest) request).getRequestURI();
      ActivityContext.set(ActivityContext.isPassivePath(path));
      try {
        sessions.doFilter(request, response, chain);
      } finally {
        ActivityContext.clear();
      }
    };
    FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
    registration.setName("shopSessionFilter");
    registration.setOrder(SessionRepositoryFilter.DEFAULT_ORDER);
    return registration;
  }

  static CookieSerializer cookieSerializer(ShopProperties shopProperties) {
    DefaultCookieSerializer serializer = new DefaultCookieSerializer() {
      @Override
      public void writeCookieValue(CookieValue cookieValue) {
        Object maxAge = cookieValue.getRequest().getAttribute(COOKIE_MAX_AGE);
        if (maxAge instanceof Integer seconds && !cookieValue.getCookieValue().isEmpty()) {
          cookieValue.setCookieMaxAge(seconds);
        }
        super.writeCookieValue(cookieValue);
      }
    };
    serializer.setCookieName(COOKIE_NAME);
    serializer.setCookiePath("/");
    serializer.setUseHttpOnlyCookie(true);
    serializer.setSameSite("Lax");
    serializer.setUseSecureCookie(shopProperties.secureCookies());
    return serializer;
  }

  /** Removes expired sessions. Safe when two copies run it together. */
  @Scheduled(fixedDelay = 10, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
  void removeExpiredSessions() {
    shopSessionRepository.cleanUpExpiredSessions();
  }
}

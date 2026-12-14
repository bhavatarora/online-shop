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
 * Sessions in PostgreSQL through Spring Session JDBC (LLD section 6). The cookie {@code SHOP_SESSION} holds only the
 * random session ID: HttpOnly, SameSite=Lax, Secure in production, kept for the maximum life of the session.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SessionConfig {

  static final String COOKIE_NAME = "SHOP_SESSION";
  /** Set at login: how long the browser keeps the cookie, in seconds (the role's maximum life). */
  static final String COOKIE_MAX_AGE = SessionConfig.class.getName() + ".cookieMaxAge";

  private final ShopSessionRepository repository;

  SessionConfig(JdbcTemplate jdbc, TransactionTemplate tx, ShopProperties shop) {
    JdbcIndexedSessionRepository store = new JdbcIndexedSessionRepository(jdbc, tx);
    store.setDefaultMaxInactiveInterval(shop.session().customerIdle());
    store.setFlushMode(FlushMode.ON_SAVE);
    store.setSaveMode(SaveMode.ON_SET_ATTRIBUTE);
    this.repository = new ShopSessionRepository(store, shop.session().activitySaveInterval());
  }

  @Bean
  ShopSessionRepository shopSessionRepository() {
    return repository;
  }

  @Bean
  FilterRegistrationBean<Filter> shopSessionFilter(ShopProperties shop) {
    SessionRepositoryFilter<ShopSessionRepository.ShopSession> sessions = new SessionRepositoryFilter<>(repository);
    CookieHttpSessionIdResolver resolver = new CookieHttpSessionIdResolver();
    resolver.setCookieSerializer(cookieSerializer(shop));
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

  static CookieSerializer cookieSerializer(ShopProperties shop) {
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
    serializer.setUseSecureCookie(shop.secureCookies());
    return serializer;
  }

  /** Spring Session removes old sessions itself (LLD section 7, jobs). Safe when two copies run it together. */
  @Scheduled(fixedDelay = 10, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
  void removeExpiredSessions() {
    repository.cleanUpExpiredSessions();
  }
}

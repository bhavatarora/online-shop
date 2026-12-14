package com.shop.identity.session;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;

/**
 * Spring Session's PostgreSQL store, with one change: activity is saved at most once per
 * {@code activitySaveInterval} (one minute; 15 seconds locally), and never for live updates or notification requests,
 * so polling cannot keep a session alive.
 */
public class ShopSessionRepository implements FindByIndexNameSessionRepository<ShopSessionRepository.ShopSession> {

  private final JdbcIndexedSessionRepository jdbcIndexedSessionRepository;
  /** The same store, through its public interface (its session class is not public). */
  private final FindByIndexNameSessionRepository<Session> store;
  private final Duration activitySaveInterval;

  @SuppressWarnings({"unchecked", "rawtypes"})
  public ShopSessionRepository(JdbcIndexedSessionRepository jdbcIndexedSessionRepository, Duration activitySaveInterval) {
    this.jdbcIndexedSessionRepository = jdbcIndexedSessionRepository;
    this.store = (FindByIndexNameSessionRepository) jdbcIndexedSessionRepository;
    this.activitySaveInterval = activitySaveInterval;
  }

  @Override
  public ShopSession createSession() {
    return new ShopSession(store.createSession());
  }

  @Override
  public void save(ShopSession session) {
    store.save(session.inner);
  }

  @Override
  public ShopSession findById(String id) {
    Session inner = store.findById(id);
    return inner == null ? null : new ShopSession(inner);
  }

  @Override
  public void deleteById(String id) {
    store.deleteById(id);
  }

  @Override
  public Map<String, ShopSession> findByIndexNameAndIndexValue(String indexName, String indexValue) {
    return store.findByIndexNameAndIndexValue(indexName, indexValue).entrySet().stream()
        .collect(Collectors.toMap(Map.Entry::getKey, e -> new ShopSession(e.getValue())));
  }

  public void cleanUpExpiredSessions() {
    jdbcIndexedSessionRepository.cleanUpExpiredSessions();
  }

  /** A session whose last-activity time is written only when it is due. */
  public final class ShopSession implements Session {

    private final Session inner;

    private ShopSession(Session inner) {
      this.inner = inner;
    }

    @Override
    public void setLastAccessedTime(Instant time) {
      if (ActivityContext.isPassive()) {
        return;
      }
      Instant saved = inner.getLastAccessedTime();
      if (saved == null || !time.isBefore(saved.plus(activitySaveInterval))) {
        inner.setLastAccessedTime(time);
      }
    }

    @Override
    public String getId() {
      return inner.getId();
    }

    @Override
    public String changeSessionId() {
      return inner.changeSessionId();
    }

    @Override
    public <T> T getAttribute(String name) {
      return inner.getAttribute(name);
    }

    @Override
    public Set<String> getAttributeNames() {
      return inner.getAttributeNames();
    }

    @Override
    public void setAttribute(String name, Object value) {
      inner.setAttribute(name, value);
    }

    @Override
    public void removeAttribute(String name) {
      inner.removeAttribute(name);
    }

    @Override
    public Instant getCreationTime() {
      return inner.getCreationTime();
    }

    @Override
    public Instant getLastAccessedTime() {
      return inner.getLastAccessedTime();
    }

    @Override
    public void setMaxInactiveInterval(Duration interval) {
      inner.setMaxInactiveInterval(interval);
    }

    @Override
    public Duration getMaxInactiveInterval() {
      return inner.getMaxInactiveInterval();
    }

    @Override
    public boolean isExpired() {
      return inner.isExpired();
    }
  }
}

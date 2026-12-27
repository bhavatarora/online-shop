package com.shop.notification.domain;

import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.SessionValidity;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Tells open browsers to load their notices again. Every copy of the application listens to PostgreSQL on its own
 * connection, outside the pool, so a notice saved by any copy reaches the browsers connected to all of them. The
 * browser only hears "refresh" and asks for its notices itself; nothing else is sent.
 */
@Component
public class LiveUpdates {

  private static final Logger log = LoggerFactory.getLogger(LiveUpdates.class);
  public static final int MAX_PER_USER = 5;
  private static final Duration OPEN_FOR = Duration.ofHours(1);
  private static final Duration RECONNECT_AFTER = Duration.ofSeconds(5);

  private final DataSourceProperties dataSourceProperties;
  private final SessionValidity sessionValidity;
  private final TenantDirectory tenantDirectory;
  /** The open connections per reader: an account ID, or {@code ADMIN}. */
  private final Map<String, Set<Viewer>> viewers = new ConcurrentHashMap<>();
  private volatile boolean running;
  private volatile Thread listener;

  LiveUpdates(DataSourceProperties dataSourceProperties, SessionValidity sessionValidity, TenantDirectory tenantDirectory) {
    this.dataSourceProperties = dataSourceProperties;
    this.sessionValidity = sessionValidity;
    this.tenantDirectory = tenantDirectory;
  }

  private record Viewer(UUID tenantId, String reader, SseEmitter emitter, UUID userId, String sessionId) {}

  /**
   * A new connection of a browser; {@code TOO_MANY_REQUESTS} for a user who has {@value #MAX_PER_USER} open already.
   *
   * @param reader the account ID, or {@code ADMIN} for the admins' list
   */
  public SseEmitter open(String reader, UUID userId, String sessionId) {
    SseEmitter emitter = new SseEmitter(OPEN_FOR.toMillis());
    UUID tenantId = TenantContext.current().map(TenantInfo::id).orElse(TenantContext.DEFAULT_TENANT_ID);
    String key = key(tenantId, reader);
    Viewer viewer = new Viewer(tenantId, key, emitter, userId, sessionId);
    // Counting and adding together, so tabs that open at the same moment cannot pass the limit side by side.
    synchronized (viewers) {
      long open = viewers.values().stream().flatMap(Set::stream).filter(v -> v.userId().equals(userId)).count();
      if (open >= MAX_PER_USER) {
        throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
      }
      viewers.computeIfAbsent(key, r -> new CopyOnWriteArraySet<>()).add(viewer);
    }
    emitter.onCompletion(() -> remove(viewer));
    emitter.onTimeout(() -> remove(viewer));
    emitter.onError(e -> remove(viewer));
    return emitter;
  }

  /** A reader without open connections leaves the map, so it does not grow with every account that ever looked. */
  private void remove(Viewer viewer) {
    synchronized (viewers) {
      viewers.computeIfPresent(viewer.reader(), (reader, set) -> {
        set.remove(viewer);
        return set.isEmpty() ? null : set;
      });
    }
  }

  static String key(UUID tenantId, String reader) {
    return tenantId + ":" + reader;
  }

  /** What arrives from PostgreSQL: the reader whose notices changed. */
  void deliver(String reader) {
    for (Viewer v : viewers.getOrDefault(reader, Set.of())) {
      send(v, SseEmitter.event().name("refresh").data("refresh"));
    }
  }

  /** Keeps connections open through proxies, and closes those whose login has ended meanwhile. */
  @Scheduled(fixedRate = 25_000, initialDelay = 25_000)
  public void heartbeat() {
    for (TenantInfo tenant : tenantDirectory.active()) {
      if (viewers.values().stream().flatMap(Set::stream).anyMatch(v -> v.tenantId().equals(tenant.id()))) {
        TenantContext.run(tenant, () -> heartbeatTenant(tenant.id()));
      }
    }
  }

  private void heartbeatTenant(UUID tenantId) {
    // Several tabs of one browser share a login, which is checked once per round.
    Map<String, Boolean> valid = new HashMap<>();
    viewers.values().forEach(set -> set.forEach(v -> {
      if (!v.tenantId().equals(tenantId)) {
        return;
      }
      if (valid.computeIfAbsent(v.sessionId(), sessionValidity::isValid)) {
        send(v, SseEmitter.event().comment("heartbeat"));
      } else {
        remove(v);
        v.emitter().complete();
      }
    }));
  }

  private void send(Viewer v, SseEmitter.SseEventBuilder event) {
    try {
      v.emitter().send(event);
    } catch (IOException | IllegalStateException e) {
      // The browser has gone; its connection ends here.
      remove(v);
      v.emitter().completeWithError(e);
    }
  }

  /** For tests: the readers that have open connections. */
  java.util.Set<String> readers() {
    return java.util.Set.copyOf(viewers.keySet());
  }

  int openConnections() {
    return viewers.values().stream().mapToInt(Set::size).sum();
  }

  @EventListener(ApplicationReadyEvent.class)
  void startListening() {
    running = true;
    listener = Thread.ofPlatform().daemon().name("notice-listener").start(this::listen);
  }

  @PreDestroy
  void stopListening() {
    running = false;
    Thread t = listener;
    if (t != null) {
      t.interrupt();
    }
    viewers.values().forEach(set -> set.forEach(v -> v.emitter().complete()));
  }

  /** Listens until the application stops, and connects again if the connection drops. */
  private void listen() {
    while (running) {
      try (Connection connection = DriverManager.getConnection(dataSourceProperties.determineUrl(),
          dataSourceProperties.determineUsername(), dataSourceProperties.determinePassword())) {
        try (Statement statement = connection.createStatement()) {
          statement.execute("LISTEN " + Notices.CHANNEL);
        }
        PGConnection pg = connection.unwrap(PGConnection.class);
        while (running) {
          PGNotification[] arrived = pg.getNotifications(10_000);
          if (arrived != null) {
            for (PGNotification n : arrived) {
              deliver(n.getParameter());
            }
          }
        }
      } catch (SQLException | RuntimeException e) {
        // Whatever went wrong, the listener carries on: without it no browser of this copy would hear of new notices.
        if (running) {
          log.warn("Listening for notices stopped; connecting again in {} seconds", RECONNECT_AFTER.toSeconds(), e);
          try {
            Thread.sleep(RECONNECT_AFTER);
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
          }
        }
      }
    }
  }

  /** For tests, so one test's open browsers do not count for the next. */
  void closeAll() {
    synchronized (viewers) {
      viewers.values().forEach(set -> set.forEach(v -> v.emitter().complete()));
      viewers.clear();
    }
  }
}

package com.shop.identity.session;

import java.util.List;

/**
 * LLD section 6: activity is any request except live updates and notifications. Set for the current request by the
 * session filter, before Spring Session touches the session.
 */
final class ActivityContext {

  /** Requests that read but do not count as activity (and later sessions' live updates). */
  static final List<String> PASSIVE_PATHS = List.of(
      "/api/v1/events", "/api/v1/notifications", "/api/v1/admin/events", "/api/v1/admin/notifications");

  private static final ThreadLocal<Boolean> PASSIVE = ThreadLocal.withInitial(() -> false);

  private ActivityContext() {}

  static boolean isPassivePath(String path) {
    return PASSIVE_PATHS.stream().anyMatch(p -> path.equals(p) || path.startsWith(p + "/"));
  }

  static boolean isPassive() {
    return PASSIVE.get();
  }

  static void set(boolean passive) {
    PASSIVE.set(passive);
  }

  static void clear() {
    PASSIVE.remove();
  }
}

package com.shop.identity.session;

import java.util.List;

/**
 * Set by the session filter before Spring Session touches the session, so it can decide whether to save the activity.
 */
final class ActivityContext {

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

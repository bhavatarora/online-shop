package com.shop.shared;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The tenant of the current request or background task. A database connection borrows the value when it is handed
 * out, so row-level security applies to every query made through it.
 */
public final class TenantContext {

  public static final UUID DEFAULT_TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  public static final TenantInfo DEFAULT_TENANT =
      new TenantInfo(DEFAULT_TENANT_ID, "HappyBag", "http://localhost:3000", "localhost");

  private static final ThreadLocal<TenantInfo> CURRENT = new ThreadLocal<>();

  private TenantContext() {}

  public static Optional<TenantInfo> current() {
    return Optional.ofNullable(CURRENT.get());
  }

  public static TenantInfo require() {
    TenantInfo tenant = CURRENT.get();
    if (tenant == null) {
      throw new IllegalStateException("No tenant is set for this operation");
    }
    return tenant;
  }

  public static UUID requireId() {
    return require().id();
  }

  public static void set(TenantInfo tenant) {
    if (tenant == null) {
      CURRENT.remove();
    } else {
      CURRENT.set(tenant);
    }
  }

  public static void clear() {
    CURRENT.remove();
  }

  /** Restores the tenant that was set before the call, including none. */
  public static <T> T call(TenantInfo tenant, Supplier<T> action) {
    TenantInfo previous = CURRENT.get();
    CURRENT.set(tenant);
    try {
      return action.get();
    } finally {
      restore(previous);
    }
  }

  public static void run(TenantInfo tenant, Runnable action) {
    call(tenant, () -> {
      action.run();
      return null;
    });
  }

  private static void restore(TenantInfo previous) {
    if (previous == null) {
      CURRENT.remove();
    } else {
      CURRENT.set(previous);
    }
  }
}

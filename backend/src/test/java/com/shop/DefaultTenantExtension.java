package com.shop;

import com.shop.shared.TenantContext;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/** Direct service and repository tests run as the default tenant, like requests to localhost. */
public class DefaultTenantExtension implements BeforeEachCallback, AfterEachCallback {

  @Override
  public void beforeEach(ExtensionContext context) {
    TenantContext.set(TenantContext.DEFAULT_TENANT);
  }

  @Override
  public void afterEach(ExtensionContext context) {
    TenantContext.clear();
  }
}

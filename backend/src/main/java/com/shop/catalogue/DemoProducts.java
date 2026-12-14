package com.shop.catalogue;

import java.util.Map;
import java.util.UUID;

/** Products to try the shop with on a local computer. */
public interface DemoProducts {

  boolean noProductsYet();

  /**
   * Creates and publishes the demo products that are not there yet; other products stay as they are.
   *
   * @return how many of each new variant to put into stock
   */
  Map<UUID, Integer> create();
}

/**
 * Orders module: placing and handling orders, outside orders and returns (sessions 12 to 14).
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside. See LLD section 1.
 */
@ApplicationModule(allowedDependencies = {"cart", "customer", "catalogue", "inventory", "delivery", "payments", "settings", "shared"})
package com.shop.orders;

import org.springframework.modulith.ApplicationModule;

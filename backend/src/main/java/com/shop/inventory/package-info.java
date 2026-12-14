/**
 * Inventory module: stock levels, reservations and movements (session 8).
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside. See LLD section 1.
 */
@ApplicationModule(allowedDependencies = {"settings", "shared"})
package com.shop.inventory;

import org.springframework.modulith.ApplicationModule;

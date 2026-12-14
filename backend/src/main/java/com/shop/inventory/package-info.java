/**
 * Inventory module: stock levels, reservations and movements.
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside.
 */
@ApplicationModule(allowedDependencies = {"settings", "shared"})
package com.shop.inventory;

import org.springframework.modulith.ApplicationModule;

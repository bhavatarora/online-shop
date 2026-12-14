/**
 * Cart module: one cart per account.
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside.
 */
@ApplicationModule(allowedDependencies = {"catalogue", "inventory", "settings", "shared"})
package com.shop.cart;

import org.springframework.modulith.ApplicationModule;

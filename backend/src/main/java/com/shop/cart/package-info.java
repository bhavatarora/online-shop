/**
 * Cart module: one cart per account (session 10).
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside. See LLD section 1.
 */
@ApplicationModule(allowedDependencies = {"catalogue", "inventory", "settings", "shared"})
package com.shop.cart;

import org.springframework.modulith.ApplicationModule;

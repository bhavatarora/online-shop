/**
 * Identity module: users, Google login, sessions and roles.
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside.
 */
@ApplicationModule(allowedDependencies = {"customer", "settings", "shared"})
package com.shop.identity;

import org.springframework.modulith.ApplicationModule;

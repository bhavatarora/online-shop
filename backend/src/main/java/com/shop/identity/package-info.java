/**
 * Identity module: users, Google login, sessions and roles (session 4).
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside. See LLD section 1.
 */
@ApplicationModule(allowedDependencies = {"customer", "settings", "shared"})
package com.shop.identity;

import org.springframework.modulith.ApplicationModule;

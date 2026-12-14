/**
 * Notification module: notifications, emails, live updates and stock alerts (session 15).
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside. See LLD section 1.
 */
@ApplicationModule(allowedDependencies = {"customer", "catalogue", "inventory", "settings", "shared"})
package com.shop.notification;

import org.springframework.modulith.ApplicationModule;

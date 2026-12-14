/**
 * Notification module: notifications, emails, live updates and stock alerts.
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside.
 */
@ApplicationModule(allowedDependencies = {"customer", "catalogue", "inventory", "settings", "shared"})
package com.shop.notification;

import org.springframework.modulith.ApplicationModule;

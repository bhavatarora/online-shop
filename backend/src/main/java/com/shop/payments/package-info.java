/**
 * Payments module: payments, refunds, provider messages and the payment simulator.
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside.
 */
@ApplicationModule(allowedDependencies = {"settings", "shared"})
package com.shop.payments;

import org.springframework.modulith.ApplicationModule;

/**
 * Payments module: payments, refunds, provider messages and the payment simulator (session 11).
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside. See LLD section 1.
 */
@ApplicationModule(allowedDependencies = {"settings", "shared"})
package com.shop.payments;

import org.springframework.modulith.ApplicationModule;

/**
 * Shared code used by every module: IDs, money, errors, request ID, paging, idempotency (session 3).
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside. See LLD section 1.
 */
@ApplicationModule(allowedDependencies = {})
package com.shop.shared;

import org.springframework.modulith.ApplicationModule;

/**
 * Shared code used by every module: IDs, money, errors, request ID, paging, idempotency.
 *
 * <p>Public interface, events and enums in this package; {@code web}, {@code domain} and
 * {@code data} inside.
 */
@ApplicationModule(allowedDependencies = {})
package com.shop.shared;

import org.springframework.modulith.ApplicationModule;

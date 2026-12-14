/** One cart per account. */
@ApplicationModule(allowedDependencies = {"catalogue", "inventory", "settings", "shared"})
package com.shop.cart;

import org.springframework.modulith.ApplicationModule;

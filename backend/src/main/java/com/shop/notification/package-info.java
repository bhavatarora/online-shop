/** Notices in the bell, emails and live updates; besides its own needs, it only knows the events of orders and payments. */
@ApplicationModule(allowedDependencies = {
    "customer", "catalogue", "inventory", "settings", "shared", "tenant", "orders :: events", "payments :: events"})
package com.shop.notification;

import org.springframework.modulith.ApplicationModule;

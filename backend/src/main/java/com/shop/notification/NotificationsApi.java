package com.shop.notification;

import java.util.UUID;

public interface NotificationsApi {

  /** The customer deleted their account: their notices, emails and alerts go. Requires an existing transaction. */
  void forget(UUID accountId);
}

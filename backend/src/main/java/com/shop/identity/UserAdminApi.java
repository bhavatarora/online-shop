package com.shop.identity;

import java.util.UUID;

/** Blocking and unblocking customers, for the admin pages. */
public interface UserAdminApi {

  /**
   * Blocks the user of this account: status BLOCKED, a history row, and all of the user's sessions deleted, so they
   * are logged out everywhere at once. An admin cannot block themselves.
   */
  void block(UUID accountId, String reason, UUID adminUserId);

  void unblock(UUID accountId, String reason, UUID adminUserId);
}

package com.shop.identity;

import java.util.UUID;

public interface UserAdminApi {

  /**
   * Also deletes all of the user's sessions, so they are logged out everywhere at once. An admin cannot block
   * themselves.
   */
  void block(UUID accountId, String reason, UUID adminUserId);

  void unblock(UUID accountId, String reason, UUID adminUserId);
}

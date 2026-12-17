package com.shop.identity;

import java.util.UUID;

public interface UserAdminApi {

  /**
   * Also deletes all of the user's sessions, so they are logged out everywhere at once. An admin cannot block
   * themselves.
   */
  void block(UUID accountId, String reason, UUID adminUserId);

  void unblock(UUID accountId, String reason, UUID adminUserId);

  /**
   * The customer deletes their account: the user is DELETED, its login methods go, so the same Google login later makes
   * a new account, and all its sessions end. Requires an existing transaction; does nothing for an account without a
   * user.
   */
  void deleteUser(UUID accountId);
}

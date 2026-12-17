package com.shop.identity.domain;

import com.shop.identity.UserAdminApi;
import com.shop.identity.UserStatus;
import com.shop.identity.data.UserHistoryEntity;
import com.shop.identity.data.UserHistoryRepository;
import com.shop.identity.session.Sessions;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.Ids;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserAdminService implements UserAdminApi {

  private final JdbcClient jdbcClient;
  private final UserHistoryRepository userHistoryRepository;
  private final Sessions sessions;
  private final Clock clock;

  UserAdminService(JdbcClient jdbcClient, UserHistoryRepository userHistoryRepository, Sessions sessions, Clock clock) {
    this.jdbcClient = jdbcClient;
    this.userHistoryRepository = userHistoryRepository;
    this.sessions = sessions;
    this.clock = clock;
  }

  @Override
  @Transactional
  public void block(UUID accountId, String reason, UUID adminUserId) {
    UUID userId = change(accountId, reason, adminUserId, UserStatus.ACTIVE, UserStatus.BLOCKED,
        UserHistoryEntity.Action.BLOCKED);
    sessions.endAllOf(userId);
  }

  @Override
  @Transactional
  public void unblock(UUID accountId, String reason, UUID adminUserId) {
    change(accountId, reason, adminUserId, UserStatus.BLOCKED, UserStatus.ACTIVE, UserHistoryEntity.Action.UNBLOCKED);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void deleteUser(UUID accountId) {
    UUID userId = jdbcClient.sql("select id from identity.app_user where account_id = :account")
        .param("account", accountId).query(UUID.class).optional().orElse(null);
    if (userId == null) {
      return;
    }
    int changed = jdbcClient.sql("""
            update identity.app_user set status = 'DELETED', updated_at = now()
            where id = :id and status <> 'DELETED'""")
        .param("id", userId).update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    jdbcClient.sql("delete from identity.login_method where user_id = :id").param("id", userId).update();
    userHistoryRepository.save(new UserHistoryEntity(Ids.newId(), userId, UserHistoryEntity.Action.DELETED,
        "Deleted by the customer", userId, clock.instant()));
    sessions.endAllOf(userId);
  }

  private UUID change(
      UUID accountId, String reason, UUID adminUserId, UserStatus from, UserStatus to, UserHistoryEntity.Action action) {
    String cleanReason = reason == null ? "" : reason.trim();
    if (cleanReason.isEmpty() || cleanReason.length() > 200) {
      throw ApiException.validation(List.of(new FieldError("reason", "Enter a reason of up to 200 characters")));
    }
    UUID userId = jdbcClient.sql("select id from identity.app_user where account_id = :account")
        .param("account", accountId).query(UUID.class).optional()
        .orElseThrow(ApiException::notFound);
    if (userId.equals(adminUserId)) {
      throw new ApiException(ErrorCode.FORBIDDEN, "An admin cannot block or unblock themselves");
    }
    // Status changes are plain SQL that checks the old status; no row changed means someone else got there first.
    int changed = jdbcClient.sql("""
            update identity.app_user set status = cast(:to as identity.user_status), updated_at = now()
            where id = :id and status = cast(:from as identity.user_status)""")
        .param("to", to.name()).param("from", from.name()).param("id", userId)
        .update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    userHistoryRepository.save(new UserHistoryEntity(Ids.newId(), userId, action, cleanReason, adminUserId, clock.instant()));
    return userId;
  }
}

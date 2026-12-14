package com.shop.identity.data;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AppUserRepository extends JpaRepository<AppUserEntity, UUID> {

  /** What every request checks (LLD section 6): status, role and account of the session's user. */
  @Query(value = "select cast(status as text) as status, cast(role as text) as role, account_id as accountId"
      + " from identity.app_user where id = :id", nativeQuery = true)
  Optional<UserState> state(UUID id);

  interface UserState {
    String getStatus();

    String getRole();

    UUID getAccountId();
  }
}

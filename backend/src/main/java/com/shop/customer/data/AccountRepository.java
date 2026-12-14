package com.shop.customer.data;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<AccountEntity, UUID> {

  /** Locks the account row, so changes to one customer's addresses happen one at a time. */
  @Query(value = "select id from customer.account where id = :id for update", nativeQuery = true)
  Optional<UUID> lock(UUID id);
}

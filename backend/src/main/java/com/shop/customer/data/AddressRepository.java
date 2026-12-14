package com.shop.customer.data;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Every query has the account in it: an address is only ever found through its owner, so another customer's
 * address is simply not found.
 */
public interface AddressRepository extends JpaRepository<AddressEntity, UUID> {

  @Query("select a from AddressEntity a where a.accountId = :accountId order by a.isDefault desc, a.id desc")
  List<AddressEntity> listOf(UUID accountId);

  @Query("select a from AddressEntity a where a.id = :id and a.accountId = :accountId")
  Optional<AddressEntity> findOwn(UUID id, UUID accountId);

  long countByAccountId(UUID accountId);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("update AddressEntity a set a.isDefault = false where a.accountId = :accountId and a.isDefault = true")
  void clearDefault(UUID accountId);
}

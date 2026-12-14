package com.shop.customer;

import java.util.Optional;
import java.util.UUID;

public interface CustomerApi {

  /** Requires an existing transaction, so the account, user and login method are created together. */
  UUID createWebsiteAccount(String name, String email);

  /** The email comes from Google and is read-only for the customer; it is updated at each login. */
  void updateContactEmail(UUID accountId, String email);

  Optional<AccountSummary> find(UUID accountId);

  /** Only an address of this account. */
  Optional<DeliveryAddress> address(UUID accountId, UUID addressId);

  /** {@code line2} and {@code landmark} can be null. */
  record DeliveryAddress(
      String recipientName, String phone, String line1, String line2, String landmark, String city, IndianState state,
      String pinCode) {}

  record AccountSummary(UUID id, String name, String email, String phone) {}
}

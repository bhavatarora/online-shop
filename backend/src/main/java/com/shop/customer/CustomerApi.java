package com.shop.customer;

import java.util.Optional;
import java.util.UUID;

public interface CustomerApi {

  /** Requires an existing transaction, so the account, user and login method are created together. */
  UUID createWebsiteAccount(String name, String email);

  /** The email comes from Google and is read-only for the customer; it is updated at each login. */
  void updateContactEmail(UUID accountId, String email);

  /**
   * A customer an admin enters for a phone or WhatsApp order, who may never log in. Requires an existing transaction.
   * Mistakes are answered with field names below {@code newCustomer.}.
   *
   * @param email can be null
   */
  UUID createAccountByAdmin(String name, String phone, String email, UUID actorId);

  /** The address trimmed, with the phone as +91 and 10 digits; mistakes are answered with field names below {@code address.}. */
  DeliveryAddress checkAddress(DeliveryAddress typed);

  /**
   * The customer deleted their account: name, email and phone are cleared and the addresses deleted. The account itself
   * stays, because orders and payments point to it. Requires an existing transaction.
   */
  void erase(UUID accountId);

  Optional<AccountSummary> find(UUID accountId);

  /** Only an address of this account. */
  Optional<DeliveryAddress> address(UUID accountId, UUID addressId);

  /** {@code line2} and {@code landmark} can be null. */
  record DeliveryAddress(
      String recipientName, String phone, String line1, String line2, String landmark, String city, IndianState state,
      String pinCode) {}

  record AccountSummary(UUID id, String name, String email, String phone) {}
}

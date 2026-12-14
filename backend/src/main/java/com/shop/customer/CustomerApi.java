package com.shop.customer;

import java.util.Optional;
import java.util.UUID;

/** The customer module's public interface. */
public interface CustomerApi {

  /**
   * Creates the account of a person logging in for the first time (source WEBSITE). Requires an existing
   * transaction, so the account, user and login method are created together.
   */
  UUID createWebsiteAccount(String name, String email);

  /** The email comes from Google and is read-only for the customer; it is updated at each login. */
  void updateContactEmail(UUID accountId, String email);

  Optional<AccountSummary> find(UUID accountId);

  record AccountSummary(UUID id, String name, String email, String phone) {}
}

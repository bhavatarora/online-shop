package com.shop.customer.domain;

import com.shop.customer.AccountSource;
import com.shop.customer.CustomerApi;
import com.shop.customer.data.AccountEntity;
import com.shop.customer.data.AccountRepository;
import com.shop.customer.data.AddressRepository;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.Ids;
import com.shop.shared.IndianFormats;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class CustomerService implements CustomerApi {

  private final AccountRepository accountRepository;
  private final AddressRepository addressRepository;
  private final JdbcClient jdbcClient;
  private final Clock clock;

  CustomerService(
      AccountRepository accountRepository, AddressRepository addressRepository, JdbcClient jdbcClient, Clock clock) {
    this.accountRepository = accountRepository;
    this.addressRepository = addressRepository;
    this.jdbcClient = jdbcClient;
    this.clock = clock;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public UUID createWebsiteAccount(String name, String email) {
    AccountEntity account = new AccountEntity(Ids.newId(), name, email, AccountSource.WEBSITE, null, clock.instant());
    return accountRepository.save(account).id();
  }

  /** A plain check that catches typing mistakes; whether the address works shows when a message is sent. */
  private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public UUID createAccountByAdmin(String name, String phone, String email, UUID actorId) {
    List<FieldError> errors = new ArrayList<>();
    String cleanName = AddressRules.required(name, "newCustomer.name", 100, "Enter the customer's name", errors);
    String cleanPhone = IndianFormats.mobile(phone).orElse(null);
    if (cleanPhone == null) {
      errors.add(new FieldError("newCustomer.phone", "Enter a 10-digit Indian mobile number"));
    }
    String cleanEmail = AddressRules.optional(email, "newCustomer.email", 254, errors);
    if (cleanEmail != null && !EMAIL.matcher(cleanEmail).matches()) {
      errors.add(new FieldError("newCustomer.email", "Enter an email address such as name@example.com"));
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    Instant now = clock.instant();
    AccountEntity account = new AccountEntity(Ids.newId(), cleanName, cleanEmail, AccountSource.ADMIN, actorId, now);
    account.changeProfile(cleanName, cleanPhone, now);
    // Written at once, because the order that follows is saved with plain SQL that must see the account.
    return accountRepository.saveAndFlush(account).id();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void erase(UUID accountId) {
    jdbcClient.sql("delete from customer.address where account_id = :id").param("id", accountId).update();
    jdbcClient.sql("""
            update customer.account
            set name = null, contact_email = null, phone = null, deleted_at = now(), updated_at = now()
            where id = :id""")
        .param("id", accountId).update();
  }

  @Override
  public DeliveryAddress checkAddress(DeliveryAddress typed) {
    return AddressRules.check(typed, "address.");
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void updateContactEmail(UUID accountId, String email) {
    accountRepository.findById(accountId)
        .filter(a -> !Objects.equals(a.contactEmail(), email))
        .ifPresent(a -> a.changeContactEmail(email, clock.instant()));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<AccountSummary> find(UUID accountId) {
    return accountRepository.findById(accountId).map(a -> new AccountSummary(a.id(), a.name(), a.contactEmail(), a.phone()));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<DeliveryAddress> address(UUID accountId, UUID addressId) {
    return addressRepository.findOwn(addressId, accountId).map(a -> new DeliveryAddress(a.recipientName(), a.phone(),
        a.line1(), a.line2(), a.landmark(), a.city(), a.state(), a.pinCode()));
  }
}

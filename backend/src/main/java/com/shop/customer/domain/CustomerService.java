package com.shop.customer.domain;

import com.shop.customer.AccountSource;
import com.shop.customer.CustomerApi;
import com.shop.customer.data.AccountEntity;
import com.shop.customer.data.AccountRepository;
import com.shop.shared.Ids;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class CustomerService implements CustomerApi {

  private final AccountRepository accountRepository;
  private final Clock clock;

  CustomerService(AccountRepository accountRepository, Clock clock) {
    this.accountRepository = accountRepository;
    this.clock = clock;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public UUID createWebsiteAccount(String name, String email) {
    AccountEntity account = new AccountEntity(Ids.newId(), name, email, AccountSource.WEBSITE, null, clock.instant());
    return accountRepository.save(account).id();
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
}

package com.shop.identity.domain;

import com.shop.customer.CustomerApi;
import com.shop.identity.UserRole;
import com.shop.identity.UserStatus;
import com.shop.identity.data.AppUserEntity;
import com.shop.identity.data.AppUserRepository;
import com.shop.identity.data.LoginMethodEntity;
import com.shop.identity.data.LoginMethodRepository;
import com.shop.identity.data.UserHistoryEntity;
import com.shop.identity.data.UserHistoryRepository;
import com.shop.shared.Ids;
import com.shop.shared.ShopProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LLD section 6, steps 3 and 4. The real Google login and the simulated one both end here, so everything after
 * Google is the same.
 */
@Service
public class LoginService {

  private static final Logger log = LoggerFactory.getLogger(LoginService.class);

  /** What Google (or the simulator) tells us about the person. */
  public record GoogleIdentity(String subject, String email, boolean emailVerified, String name) {}

  public sealed interface Result {}

  public record LoggedIn(UUID userId, UUID accountId, UserRole role) implements Result {}

  public record Refused() implements Result {}

  private final AppUserRepository users;
  private final LoginMethodRepository loginMethods;
  private final UserHistoryRepository history;
  private final CustomerApi customers;
  private final ShopProperties shop;
  private final TransactionTemplate tx;
  private final Clock clock;

  LoginService(
      AppUserRepository users,
      LoginMethodRepository loginMethods,
      UserHistoryRepository history,
      CustomerApi customers,
      ShopProperties shop,
      TransactionTemplate tx,
      Clock clock) {
    this.users = users;
    this.loginMethods = loginMethods;
    this.history = history;
    this.customers = customers;
    this.shop = shop;
    this.tx = tx;
    this.clock = clock;
  }

  public Result login(GoogleIdentity identity) {
    Objects.requireNonNull(identity.subject());
    try {
      return tx.execute(status -> loginInTransaction(identity));
    } catch (DataIntegrityViolationException e) {
      // The same person logged in twice at the same moment for the first time: the other login created them.
      log.info("Login raced with another first login; using the existing user");
      return tx.execute(status -> loginInTransaction(identity));
    }
  }

  private Result loginInTransaction(GoogleIdentity identity) {
    Instant now = clock.instant();
    // Step 4: admin only if Google says the email is verified and it is in shop.admin-emails; set at each login.
    UserRole role = identity.emailVerified() && shop.isAdminEmail(identity.email()) ? UserRole.ADMIN : UserRole.CUSTOMER;

    var existing = loginMethods.findByProviderAndProviderSubject(LoginMethodEntity.Provider.GOOGLE, identity.subject());
    if (existing.isEmpty()) {
      // Step 3: a new person. Account, user and login method in one transaction.
      UUID accountId = customers.createWebsiteAccount(identity.name(), identity.email());
      AppUserEntity user = new AppUserEntity(Ids.newId(), accountId, role, now);
      user.loggedIn(role, now);
      users.saveAndFlush(user);
      loginMethods.saveAndFlush(new LoginMethodEntity(
          Ids.newId(), user.id(), LoginMethodEntity.Provider.GOOGLE, identity.subject(), identity.email(), now));
      return new LoggedIn(user.id(), accountId, role);
    }

    LoginMethodEntity method = existing.get();
    AppUserEntity user = users.findById(method.userId()).orElseThrow();
    if (user.status() != UserStatus.ACTIVE) {
      return new Refused();
    }
    if (user.role() != role) {
      history.save(new UserHistoryEntity(
          Ids.newId(), user.id(), UserHistoryEntity.Action.ROLE_CHANGED, user.role() + " to " + role, null, now));
    }
    user.loggedIn(role, now);
    if (!Objects.equals(method.email(), identity.email())) {
      method.changeEmail(identity.email(), now);
    }
    customers.updateContactEmail(user.accountId(), identity.email());
    return new LoggedIn(user.id(), user.accountId(), role);
  }
}

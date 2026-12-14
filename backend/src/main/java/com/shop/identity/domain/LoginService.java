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
 * Finds or creates the user at login. The real Google login and the simulated one both end here, so everything after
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

  private final AppUserRepository appUserRepository;
  private final LoginMethodRepository loginMethodRepository;
  private final UserHistoryRepository userHistoryRepository;
  private final CustomerApi customerApi;
  private final ShopProperties shopProperties;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;

  LoginService(
      AppUserRepository appUserRepository,
      LoginMethodRepository loginMethodRepository,
      UserHistoryRepository userHistoryRepository,
      CustomerApi customerApi,
      ShopProperties shopProperties,
      TransactionTemplate transactionTemplate,
      Clock clock) {
    this.appUserRepository = appUserRepository;
    this.loginMethodRepository = loginMethodRepository;
    this.userHistoryRepository = userHistoryRepository;
    this.customerApi = customerApi;
    this.shopProperties = shopProperties;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
  }

  public Result login(GoogleIdentity identity) {
    Objects.requireNonNull(identity.subject());
    try {
      return transactionTemplate.execute(status -> loginInTransaction(identity));
    } catch (DataIntegrityViolationException e) {
      // The same person logged in twice at the same moment for the first time: the other login created them.
      log.info("Login raced with another first login; using the existing user");
      return transactionTemplate.execute(status -> loginInTransaction(identity));
    }
  }

  private Result loginInTransaction(GoogleIdentity identity) {
    Instant now = clock.instant();
    // Admin only if Google says the email is verified and it is in shop.admin-emails; set at each login.
    UserRole role = identity.emailVerified() && shopProperties.isAdminEmail(identity.email()) ? UserRole.ADMIN : UserRole.CUSTOMER;

    var existing = loginMethodRepository.findByProviderAndProviderSubject(LoginMethodEntity.Provider.GOOGLE, identity.subject());
    if (existing.isEmpty()) {
      // A new person. Account, user and login method in one transaction.
      UUID accountId = customerApi.createWebsiteAccount(identity.name(), identity.email());
      AppUserEntity user = new AppUserEntity(Ids.newId(), accountId, role, now);
      user.loggedIn(role, now);
      appUserRepository.saveAndFlush(user);
      loginMethodRepository.saveAndFlush(new LoginMethodEntity(
          Ids.newId(), user.id(), LoginMethodEntity.Provider.GOOGLE, identity.subject(), identity.email(), now));
      return new LoggedIn(user.id(), accountId, role);
    }

    LoginMethodEntity method = existing.get();
    AppUserEntity user = appUserRepository.findById(method.userId()).orElseThrow();
    if (user.status() != UserStatus.ACTIVE) {
      return new Refused();
    }
    if (user.role() != role) {
      userHistoryRepository.save(new UserHistoryEntity(
          Ids.newId(), user.id(), UserHistoryEntity.Action.ROLE_CHANGED, user.role() + " to " + role, null, now));
    }
    user.loggedIn(role, now);
    if (!Objects.equals(method.email(), identity.email())) {
      method.changeEmail(identity.email(), now);
    }
    customerApi.updateContactEmail(user.accountId(), identity.email());
    return new LoggedIn(user.id(), user.accountId(), role);
  }
}

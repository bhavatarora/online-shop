package com.shop.flows;

import com.shop.cart.CartApi;
import com.shop.customer.CustomerApi;
import com.shop.identity.UserAdminApi;
import com.shop.notification.NotificationsApi;
import com.shop.orders.AccountOrdersApi;
import com.shop.shared.AccountLock;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A customer deletes their own account. Everything personal goes in one transaction; orders and payments stay, without
 * a name, email or phone on the account. The account lock is the one that placing an order takes, so no order can be
 * placed while the account is being deleted.
 */
@Service
public class AccountDeletion {

  private final AccountOrdersApi accountOrdersApi;
  private final UserAdminApi userAdminApi;
  private final CustomerApi customerApi;
  private final CartApi cartApi;
  private final NotificationsApi notificationsApi;
  private final AccountLock accountLock;

  AccountDeletion(
      AccountOrdersApi accountOrdersApi, UserAdminApi userAdminApi, CustomerApi customerApi, CartApi cartApi,
      NotificationsApi notificationsApi, AccountLock accountLock) {
    this.accountOrdersApi = accountOrdersApi;
    this.userAdminApi = userAdminApi;
    this.customerApi = customerApi;
    this.cartApi = cartApi;
    this.notificationsApi = notificationsApi;
    this.accountLock = accountLock;
  }

  /** {@code FORBIDDEN} for admins; {@code ACCOUNT_HAS_OPEN_ORDERS} while an order, return or refund is open. */
  @Transactional
  public void delete(UUID accountId, boolean admin) {
    if (admin) {
      throw new ApiException(ErrorCode.FORBIDDEN, "Admins cannot delete their account");
    }
    accountLock.lock(accountId);
    if (accountOrdersApi.hasOpenOrders(accountId)) {
      throw new ApiException(ErrorCode.ACCOUNT_HAS_OPEN_ORDERS);
    }
    notificationsApi.forget(accountId);
    cartApi.clear(accountId);
    customerApi.erase(accountId);
    userAdminApi.deleteUser(accountId);
  }
}

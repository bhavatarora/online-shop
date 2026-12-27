package com.shop.tenant;

import com.shop.customer.CustomerApi;
import com.shop.customer.CustomerApi.AccountSummary;
import com.shop.shared.ApiException;
import com.shop.shared.CurrentUser;
import com.shop.shared.ErrorCode;
import com.shop.shared.ShopProperties;
import org.springframework.stereotype.Component;

/** Only the configured platform administrators may manage tenants across the whole installation. */
@Component
class PlatformAdmins {

  private final CurrentUser currentUser;
  private final CustomerApi customerApi;
  private final ShopProperties shopProperties;

  PlatformAdmins(CurrentUser currentUser, CustomerApi customerApi, ShopProperties shopProperties) {
    this.currentUser = currentUser;
    this.customerApi = customerApi;
    this.shopProperties = shopProperties;
  }

  void require(boolean recentLogin) {
    String email = customerApi.find(currentUser.require().accountId()).map(AccountSummary::email).orElse(null);
    if (!shopProperties.isPlatformAdminEmail(email)) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    if (recentLogin) {
      currentUser.requireRecentLogin();
    }
  }
}

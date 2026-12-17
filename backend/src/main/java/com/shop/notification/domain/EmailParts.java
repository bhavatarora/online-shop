package com.shop.notification.domain;

import com.shop.notification.NotificationSettings;
import com.shop.notification.domain.NoticeTexts.Contact;
import com.shop.settings.SettingsApi;
import com.shop.shared.ShopProperties;
import org.springframework.stereotype.Component;

/** What every email shares: the shop's contact details as they are now, and full links to the website. */
@Component
class EmailParts {

  private final SettingsApi settingsApi;
  private final ShopProperties shopProperties;

  EmailParts(SettingsApi settingsApi, ShopProperties shopProperties) {
    this.settingsApi = settingsApi;
    this.shopProperties = shopProperties;
  }

  Contact contact() {
    return new Contact(settingsApi.text(NotificationSettings.SHOP_NAME), settingsApi.text(NotificationSettings.SHOP_EMAIL),
        settingsApi.text(NotificationSettings.SHOP_PHONE), settingsApi.text(NotificationSettings.SHOP_ADDRESS));
  }

  /** {@code /orders/261217-1234} as a full link to the website. */
  String absolute(String path) {
    String base = shopProperties.publicUrl().toString();
    return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + path;
  }
}

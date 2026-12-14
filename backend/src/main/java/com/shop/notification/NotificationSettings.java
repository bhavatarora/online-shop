package com.shop.notification;

import com.shop.settings.SettingDefinition;
import com.shop.settings.SettingDefinitions;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Settings owned by the notification module (LLD section 7). The shop name and contact details appear on every
 * screen and email, so they can be changed without a release.
 */
@Component
public class NotificationSettings implements SettingDefinitions {

  public static final String BACK_IN_STOCK_WAIT_MINUTES = "notification.back-in-stock-wait-minutes";
  public static final String ALERT_EXPIRY_DAYS = "notification.alert-expiry-days";
  public static final String SHOP_NAME = "notification.shop-name";
  public static final String SHOP_EMAIL = "notification.shop-email";
  public static final String SHOP_PHONE = "notification.shop-phone";
  public static final String SHOP_ADDRESS = "notification.shop-address";

  @Override
  public List<SettingDefinition> definitions() {
    return List.of(
        SettingDefinition.number(BACK_IN_STOCK_WAIT_MINUTES, 10, 1, 1440),
        SettingDefinition.number(ALERT_EXPIRY_DAYS, 90, 1, 365),
        SettingDefinition.text(SHOP_NAME, "HappyBag", 100),
        SettingDefinition.text(SHOP_EMAIL, "shop@example.com", 254),
        SettingDefinition.text(SHOP_PHONE, "+91 00000 00000", 20),
        SettingDefinition.text(SHOP_ADDRESS, "Shop address to be added by the owner", 300));
  }
}

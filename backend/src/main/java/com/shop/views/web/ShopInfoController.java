package com.shop.views.web;

import com.shop.delivery.DeliverySettings;
import com.shop.notification.NotificationSettings;
import com.shop.orders.OrderSettings;
import com.shop.payments.PaymentSettings;
import com.shop.settings.SettingsApi;
import com.shop.shared.ShopProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.ArrayList;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public: the shop's name, contact details, delivery charge, return policy and payment methods. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Public")
class ShopInfoController {

  private final SettingsApi settingsApi;
  private final ShopProperties shopProperties;

  ShopInfoController(SettingsApi settingsApi, ShopProperties shopProperties) {
    this.settingsApi = settingsApi;
    this.shopProperties = shopProperties;
  }

  enum PaymentMethod { ONLINE, COD }

  enum ReturnReason { DEFECTIVE, DAMAGED, WRONG_ITEM }

  record Delivery(long chargePaise, long freeFromPaise) {}

  record ReturnPolicy(boolean accepted, int days, List<ReturnReason> reasons, String text) {}

  record ShopInfo(
      String name,
      String email,
      String phone,
      String address,
      Delivery delivery,
      ReturnPolicy returnPolicy,
      List<PaymentMethod> paymentMethods) {}

  @GetMapping("/shop-info")
  @Operation(summary = "Shop name, contact details, delivery charge, return policy and payment methods")
  @Transactional(readOnly = true)
  public ShopInfo shopInfo() {
    // Online payment needs a payment provider; until a real one exists, production is COD only.
    List<PaymentMethod> methods = new ArrayList<>();
    if (settingsApi.bool(PaymentSettings.ONLINE_ENABLED) && shopProperties.payments().provider() != ShopProperties.PaymentProvider.NONE) {
      methods.add(PaymentMethod.ONLINE);
    }
    if (settingsApi.bool(PaymentSettings.COD_ENABLED)) {
      methods.add(PaymentMethod.COD);
    }
    return new ShopInfo(
        settingsApi.text(NotificationSettings.SHOP_NAME),
        settingsApi.text(NotificationSettings.SHOP_EMAIL),
        settingsApi.text(NotificationSettings.SHOP_PHONE),
        settingsApi.text(NotificationSettings.SHOP_ADDRESS),
        new Delivery(settingsApi.number(DeliverySettings.CHARGE_PAISE), settingsApi.number(DeliverySettings.FREE_FROM_PAISE)),
        new ReturnPolicy(
            settingsApi.bool(OrderSettings.RETURNS_ACCEPTED),
            (int) settingsApi.number(OrderSettings.RETURN_DAYS),
            settingsApi.list(OrderSettings.RETURN_REASONS).stream().map(ReturnReason::valueOf).toList(),
            settingsApi.text(OrderSettings.RETURN_POLICY_TEXT)),
        methods);
  }
}

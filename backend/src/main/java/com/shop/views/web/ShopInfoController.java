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

/** LLD section 8, public: the shop's name, contact details, delivery charge, return policy and payment methods. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Public")
class ShopInfoController {

  private final SettingsApi settings;
  private final ShopProperties shop;

  ShopInfoController(SettingsApi settings, ShopProperties shop) {
    this.settings = settings;
    this.shop = shop;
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
    // Online payment needs a payment provider; until a real one exists, production is COD only (LLD section 7).
    List<PaymentMethod> methods = new ArrayList<>();
    if (settings.bool(PaymentSettings.ONLINE_ENABLED) && shop.payments().provider() != ShopProperties.PaymentProvider.NONE) {
      methods.add(PaymentMethod.ONLINE);
    }
    if (settings.bool(PaymentSettings.COD_ENABLED)) {
      methods.add(PaymentMethod.COD);
    }
    return new ShopInfo(
        settings.text(NotificationSettings.SHOP_NAME),
        settings.text(NotificationSettings.SHOP_EMAIL),
        settings.text(NotificationSettings.SHOP_PHONE),
        settings.text(NotificationSettings.SHOP_ADDRESS),
        new Delivery(settings.number(DeliverySettings.CHARGE_PAISE), settings.number(DeliverySettings.FREE_FROM_PAISE)),
        new ReturnPolicy(
            settings.bool(OrderSettings.RETURNS_ACCEPTED),
            (int) settings.number(OrderSettings.RETURN_DAYS),
            settings.list(OrderSettings.RETURN_REASONS).stream().map(ReturnReason::valueOf).toList(),
            settings.text(OrderSettings.RETURN_POLICY_TEXT)),
        methods);
  }
}

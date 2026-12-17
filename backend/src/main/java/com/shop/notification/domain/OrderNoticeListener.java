package com.shop.notification.domain;

import com.shop.customer.CustomerApi;
import com.shop.customer.CustomerApi.AccountSummary;
import com.shop.notification.NotificationSettings;
import com.shop.notification.domain.NoticeTexts.Contact;
import com.shop.notification.domain.NoticeTexts.Text;
import com.shop.orders.OrderNotice;
import com.shop.payments.RefundSent;
import com.shop.settings.SettingsApi;
import com.shop.shared.ShopProperties;
import java.util.List;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Turns what happened to orders into notices and emails. Each runs after the change committed, in its own transaction,
 * and may run twice: the event key keeps it to one notice and one email.
 */
@Component
class OrderNoticeListener {

  private final Notices notices;
  private final CustomerApi customerApi;
  private final SettingsApi settingsApi;
  private final ShopProperties shopProperties;

  OrderNoticeListener(Notices notices, CustomerApi customerApi, SettingsApi settingsApi, ShopProperties shopProperties) {
    this.notices = notices;
    this.customerApi = customerApi;
    this.settingsApi = settingsApi;
    this.shopProperties = shopProperties;
  }

  @ApplicationModuleListener
  void on(OrderNotice n) {
    Text forCustomer = NoticeTexts.forCustomer(n);
    if (forCustomer != null) {
      toCustomer(n.eventId() + ":CUSTOMER", n.accountId(), n.orderId(), n.orderNumber(), forCustomer, n.lines());
    }
    Text forShop = NoticeTexts.forShop(n);
    if (forShop != null) {
      String link = "/admin/orders/" + n.orderNumber();
      String to = shopProperties.adminNotifyEmail();
      notices.add(new Notices.NewNotice(n.eventId() + ":ADMIN", null, n.orderId(), forShop, link, to,
          to == null ? null : NoticeTexts.email(null, forShop, n.lines(), absolute(link), contact())));
    }
  }

  @ApplicationModuleListener
  void on(RefundSent r) {
    toCustomer("refund:" + r.refundId() + ":CUSTOMER", r.accountId(), r.orderId(), r.orderNumber(),
        NoticeTexts.refundSent(r.orderNumber(), r.amountPaise()), List.of());
  }

  private void toCustomer(
      String eventKey, UUID accountId, UUID orderId, String orderNumber, Text text, List<OrderNotice.Line> lines) {
    String link = "/orders/" + orderNumber;
    AccountSummary account = customerApi.find(accountId).orElse(null);
    String to = account == null ? null : account.email();
    notices.add(new Notices.NewNotice(eventKey, accountId, orderId, text, link, to,
        to == null ? null : NoticeTexts.email(account.name(), text, lines, absolute(link), contact())));
  }

  /** The shop name and contact details as they are in the settings now. */
  Contact contact() {
    return new Contact(settingsApi.text(NotificationSettings.SHOP_NAME), settingsApi.text(NotificationSettings.SHOP_EMAIL),
        settingsApi.text(NotificationSettings.SHOP_PHONE), settingsApi.text(NotificationSettings.SHOP_ADDRESS));
  }

  String absolute(String path) {
    String base = shopProperties.publicUrl().toString();
    return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + path;
  }
}

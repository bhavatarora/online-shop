package com.shop.notification.domain;

import com.shop.customer.CustomerApi;
import com.shop.customer.CustomerApi.AccountSummary;
import com.shop.notification.domain.NoticeTexts.Text;
import com.shop.orders.OrderNotice;
import com.shop.payments.RefundSent;
import com.shop.shared.ShopProperties;
import com.shop.shared.TenantContext;
import com.shop.tenant.TenantDirectory;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Turns what happened to orders into notices and emails. Each runs after the change committed, in its own transaction,
 * and may run twice: the event key keeps it to one notice and one email.
 */
@Component
class OrderNoticeListener {

  private static final Logger log = LoggerFactory.getLogger(OrderNoticeListener.class);

  private final Notices notices;
  private final CustomerApi customerApi;
  private final EmailParts emailParts;
  private final ShopProperties shopProperties;
  private final TenantDirectory tenantDirectory;

  OrderNoticeListener(
      Notices notices, CustomerApi customerApi, EmailParts emailParts, ShopProperties shopProperties,
      TenantDirectory tenantDirectory) {
    this.notices = notices;
    this.customerApi = customerApi;
    this.emailParts = emailParts;
    this.shopProperties = shopProperties;
    this.tenantDirectory = tenantDirectory;
  }

  @ApplicationModuleListener
  void on(OrderNotice n) {
    tenantDirectory.find(n.tenantId()).ifPresentOrElse(
        tenant -> TenantContext.run(tenant, () -> handle(n)),
        () -> log.warn("Notice for inactive or unknown tenant {} skipped", n.tenantId()));
  }

  private void handle(OrderNotice n) {
    Text forCustomer = NoticeTexts.forCustomer(n);
    if (forCustomer != null) {
      toCustomer(n.eventId() + ":CUSTOMER", n.accountId(), n.orderId(), n.orderNumber(), forCustomer, n.lines());
    }
    Text forShop = NoticeTexts.forShop(n);
    if (forShop != null) {
      String link = "/admin/orders/" + n.orderNumber();
      String to = shopProperties.adminNotifyEmail(TenantContext.current().orElse(null));
      notices.add(new Notices.NewNotice(n.eventId() + ":ADMIN", null, n.orderId(), forShop, link, to,
          to == null ? null : NoticeTexts.email(null, forShop, n.lines(), emailParts.absolute(link), emailParts.contact())));
    }
  }

  @ApplicationModuleListener
  void on(RefundSent r) {
    tenantDirectory.find(r.tenantId()).ifPresentOrElse(
        tenant -> TenantContext.run(tenant, () -> toCustomer("refund:" + r.refundId() + ":CUSTOMER", r.accountId(),
            r.orderId(), r.orderNumber(), NoticeTexts.refundSent(r.orderNumber(), r.amountPaise()), List.of())),
        () -> log.warn("Refund notice for inactive or unknown tenant {} skipped", r.tenantId()));
  }

  private void toCustomer(
      String eventKey, UUID accountId, UUID orderId, String orderNumber, Text text, List<OrderNotice.Line> lines) {
    String link = "/orders/" + orderNumber;
    AccountSummary account = customerApi.find(accountId).orElse(null);
    String to = account == null ? null : account.email();
    notices.add(new Notices.NewNotice(eventKey, accountId, orderId, text, link, to,
        to == null ? null : NoticeTexts.email(account.name(), text, lines, emailParts.absolute(link), emailParts.contact())));
  }
}

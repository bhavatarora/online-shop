package com.shop.payments.domain;

import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class PaymentJobs {

  private final OnlinePayments onlinePayments;
  private final Refunds refunds;
  private final TenantDirectory tenantDirectory;

  PaymentJobs(OnlinePayments onlinePayments, Refunds refunds, TenantDirectory tenantDirectory) {
    this.onlinePayments = onlinePayments;
    this.refunds = refunds;
    this.tenantDirectory = tenantDirectory;
  }

  @Scheduled(fixedDelayString = "${shop.jobs.check-payments}", initialDelayString = "${shop.jobs.check-payments}")
  void checkPayments() {
    for (TenantInfo tenant : tenantDirectory.active()) {
      TenantContext.run(tenant, onlinePayments::checkOpenPayments);
    }
  }

  @Scheduled(fixedDelayString = "${shop.jobs.send-refunds}", initialDelayString = "${shop.jobs.send-refunds}")
  void sendRefunds() {
    for (TenantInfo tenant : tenantDirectory.active()) {
      TenantContext.run(tenant, refunds::sendDue);
    }
  }
}

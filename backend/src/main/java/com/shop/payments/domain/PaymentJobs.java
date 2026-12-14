package com.shop.payments.domain;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class PaymentJobs {

  private final OnlinePayments onlinePayments;
  private final Refunds refunds;

  PaymentJobs(OnlinePayments onlinePayments, Refunds refunds) {
    this.onlinePayments = onlinePayments;
    this.refunds = refunds;
  }

  @Scheduled(fixedDelayString = "${shop.jobs.check-payments}", initialDelayString = "${shop.jobs.check-payments}")
  void checkPayments() {
    onlinePayments.checkOpenPayments();
  }

  @Scheduled(fixedDelayString = "${shop.jobs.send-refunds}", initialDelayString = "${shop.jobs.send-refunds}")
  void sendRefunds() {
    refunds.sendDue();
  }
}

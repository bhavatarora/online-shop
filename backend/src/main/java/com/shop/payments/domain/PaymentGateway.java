package com.shop.payments.domain;

import com.shop.payments.PaymentProvider;
import com.shop.payments.ProviderEvent;
import java.util.UUID;
import org.springframework.http.HttpHeaders;

/**
 * One adapter per payment provider. Never called with a transaction open. {@code create} and {@code refund} are safe to
 * repeat with the same ID.
 */
public interface PaymentGateway {

  PaymentProvider provider();

  CreatedPayment create(UUID paymentId, String orderNumber, long amountPaise, String returnUrl);

  PaymentResult check(String providerOrderRef);

  RefundResult refund(UUID refundId, String providerPaymentRef, long amountPaise);

  RefundResult checkRefund(UUID refundId);

  /** @throws com.shop.shared.ApiException FORBIDDEN if the signature is wrong */
  ProviderEventData verify(HttpHeaders headers, byte[] body);

  record CreatedPayment(String providerOrderRef, String checkoutUrl) {}

  enum PaymentState { OPEN, PAID, FAILED }

  /** The reference and the amount only for PAID. */
  record PaymentResult(PaymentState state, String providerPaymentRef, long amountPaise) {}

  enum RefundState { PROCESSING, SENT, FAILED }

  record RefundResult(RefundState state, String providerRefundRef, String failureReason) {}

  /** @param refundId ours, which we gave the provider with the refund */
  record ProviderEventData(
      String eventId, ProviderEvent type, String providerOrderRef, String providerPaymentRef, UUID refundId,
      long amountPaise) {}
}

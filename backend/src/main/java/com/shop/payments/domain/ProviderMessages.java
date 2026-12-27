package com.shop.payments.domain;

import com.shop.payments.Payment;
import com.shop.payments.PaymentProvider;
import com.shop.payments.ProviderEvent;
import com.shop.payments.domain.PaymentGateway.ProviderEventData;
import com.shop.shared.ApiException;
import com.shop.shared.Ids;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Messages from the payment provider. Each is stored and applied in one transaction, so it counts exactly once. */
@Service
public class ProviderMessages {

  private static final Logger log = LoggerFactory.getLogger(ProviderMessages.class);

  private final ObjectProvider<PaymentGateway> paymentGateway;
  private final PaymentStore paymentStore;
  private final OnlinePayments onlinePayments;
  private final Refunds refunds;
  private final JdbcClient jdbcClient;
  private final JsonMapper jsonMapper;

  ProviderMessages(
      ObjectProvider<PaymentGateway> paymentGateway, PaymentStore paymentStore, OnlinePayments onlinePayments,
      Refunds refunds, JdbcClient jdbcClient, JsonMapper jsonMapper) {
    this.paymentGateway = paymentGateway;
    this.paymentStore = paymentStore;
    this.onlinePayments = onlinePayments;
    this.refunds = refunds;
    this.jdbcClient = jdbcClient;
    this.jsonMapper = jsonMapper;
  }

  @Transactional
  public void receive(String providerName, HttpHeaders headers, byte[] body) {
    PaymentGateway gateway = paymentGateway.getIfAvailable();
    if (gateway == null || !gateway.provider().name().equalsIgnoreCase(providerName)) {
      throw ApiException.notFound();
    }
    ProviderEventData event = gateway.verify(headers, body);
    Payment payment = event.providerOrderRef() == null ? null
        : paymentStore.byProviderRef(gateway.provider(), event.providerOrderRef()).orElse(null);
    if (!store(gateway.provider(), event, payment == null ? null : payment.id())) {
      return; // received before
    }
    switch (event.type()) {
      case PAYMENT_SUCCEEDED, PAYMENT_FAILED -> {
        if (payment == null) {
          log.error("Message {} is about an unknown payment {}", event.eventId(), event.providerOrderRef());
        } else if (event.type() == ProviderEvent.PAYMENT_SUCCEEDED) {
          onlinePayments.succeeded(payment.id(), event.providerPaymentRef(), event.amountPaise());
        } else {
          onlinePayments.failed(payment.id(), "Reported by the payment provider");
        }
      }
      case REFUND_SENT, REFUND_FAILED -> {
        // A refund the shop does not know, such as one made in the provider's own dashboard, is noted and the message
        // accepted, like an unknown payment; refusing it would make the provider send it again and again.
        if (!paymentStore.refundExists(event.refundId())) {
          log.error("Message {} is about an unknown refund {}", event.eventId(), event.refundId());
        } else if (event.type() == ProviderEvent.REFUND_SENT) {
          refunds.sent(event.refundId(), null);
        } else {
          refunds.failed(event.refundId(), "Reported by the payment provider");
        }
      }
      case OTHER -> { }
    }
  }

  private boolean store(PaymentProvider provider, ProviderEventData event, UUID paymentId) {
    Map<String, Object> used = new LinkedHashMap<>();
    used.put("orderRef", event.providerOrderRef());
    used.put("refundId", event.refundId());
    used.put("amountPaise", event.amountPaise());
    return jdbcClient.sql("""
            insert into payments.provider_message
              (id, provider, provider_event_id, payment_id, event_type, payload, processed_at)
            values (:id, cast(:provider as payments.payment_provider), :eventId, cast(:paymentId as uuid),
                    cast(:type as payments.provider_event), cast(:payload as jsonb), now())
            on conflict (tenant_id, provider, provider_event_id) do nothing""")
        .param("id", Ids.newId()).param("provider", provider.name()).param("eventId", event.eventId())
        .param("paymentId", PaymentStore.text(paymentId)).param("type", event.type().name())
        .param("payload", jsonMapper.writeValueAsString(used)).update() == 1;
  }
}

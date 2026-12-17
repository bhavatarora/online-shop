package com.shop.payments.domain;

import com.shop.payments.Payment;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentSettings;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentsApi;
import com.shop.payments.Refund;
import com.shop.payments.domain.PaymentGateway.CreatedPayment;
import com.shop.settings.SettingsApi;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.Ids;
import com.shop.shared.ShopProperties;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class PaymentService implements PaymentsApi {

  private final PaymentStore paymentStore;
  private final OnlinePayments onlinePayments;
  private final Refunds refunds;
  private final ObjectProvider<PaymentGateway> paymentGateway;
  private final ShopProperties shopProperties;
  private final SettingsApi settingsApi;
  private final JdbcClient jdbcClient;
  private final Clock clock;

  PaymentService(
      PaymentStore paymentStore, OnlinePayments onlinePayments, Refunds refunds,
      ObjectProvider<PaymentGateway> paymentGateway, ShopProperties shopProperties, SettingsApi settingsApi,
      JdbcClient jdbcClient, Clock clock) {
    this.paymentStore = paymentStore;
    this.onlinePayments = onlinePayments;
    this.refunds = refunds;
    this.paymentGateway = paymentGateway;
    this.shopProperties = shopProperties;
    this.settingsApi = settingsApi;
    this.jdbcClient = jdbcClient;
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean onlineOffered() {
    return paymentGateway.getIfAvailable() != null && settingsApi.bool(PaymentSettings.ONLINE_ENABLED);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean codEnabled() {
    return settingsApi.bool(PaymentSettings.COD_ENABLED);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean codOffered(long totalPaise) {
    return codEnabled() && totalPaise <= settingsApi.number(PaymentSettings.COD_MAX_PAISE);
  }

  @Override
  @Transactional(readOnly = true)
  public List<Payment> payments(UUID orderId) {
    return paymentStore.payments(orderId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<Refund> refunds(UUID orderId) {
    return paymentStore.refunds(orderId);
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> paidWithoutRefund(Collection<UUID> paymentIds) {
    if (paymentIds.isEmpty()) {
      return Set.of();
    }
    return Set.copyOf(jdbcClient.sql("""
            select p.id from payments.payment p
            where p.id in (:ids) and p.status in ('PAID', 'COLLECTED', 'RECEIVED')
              and not exists (select 1 from payments.refund r where r.payment_id = p.id)""")
        .param("ids", paymentIds).query(UUID.class).list());
  }

  @Override
  @Transactional(readOnly = true)
  public boolean hasOpenRefunds(UUID accountId) {
    return jdbcClient.sql("select exists (select 1 from payments.refund where account_id = :accountId and status <> 'SENT')")
        .param("accountId", accountId).query(Boolean.class).single();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public UUID startOnline(UUID orderId, UUID accountId, String orderNumber, long amountPaise) {
    return paymentStore.payments(orderId).stream()
        .filter(p -> p.method() == PaymentMethod.ONLINE && p.status() == PaymentStatus.PENDING).map(Payment::id).findFirst()
        .orElseGet(() -> add(orderId, accountId, orderNumber, amountPaise, PaymentMethod.ONLINE, PaymentStatus.PENDING, null, null));
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public UUID startCod(UUID orderId, UUID accountId, String orderNumber, long amountPaise) {
    return add(orderId, accountId, orderNumber, amountPaise, PaymentMethod.COD, PaymentStatus.PENDING, null, null);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public UUID recordDirect(
      UUID orderId, UUID accountId, String orderNumber, long amountPaise, String reference, UUID actorId) {
    return add(orderId, accountId, orderNumber, amountPaise, PaymentMethod.DIRECT, PaymentStatus.PAID,
        reference(reference, "paymentReference"), actorId);
  }

  private UUID add(
      UUID orderId, UUID accountId, String orderNumber, long amountPaise, PaymentMethod method, PaymentStatus status,
      String reference, UUID actorId) {
    UUID id = Ids.newId();
    OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
    jdbcClient.sql("""
            insert into payments.payment (id, order_id, account_id, order_number, method, status, amount_paise, reference,
              paid_at, created_at)
            values (:id, :orderId, :accountId, :orderNumber, cast(:method as payments.payment_method),
              cast(:status as payments.payment_status), :amount, cast(:reference as varchar),
              case when :paid then cast(:now as timestamptz) end, :now)""")
        .param("id", id).param("orderId", orderId).param("accountId", accountId).param("orderNumber", orderNumber)
        .param("method", method.name()).param("status", status.name()).param("amount", amountPaise)
        .param("reference", reference).param("paid", status == PaymentStatus.PAID).param("now", now).update();
    paymentStore.addPaymentHistory(id, null, status, null, actorId);
    return id;
  }

  @Override
  @Transactional(propagation = Propagation.NEVER)
  public String paymentPage(UUID paymentId) {
    Payment payment = paymentStore.payment(paymentId);
    if (payment.method() != PaymentMethod.ONLINE || payment.status() != PaymentStatus.PENDING) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    if (payment.checkoutUrl() != null) {
      return payment.checkoutUrl();
    }
    PaymentGateway gateway = paymentGateway.getIfAvailable();
    if (gateway == null) {
      throw new ApiException(ErrorCode.PAYMENT_METHOD_NOT_ALLOWED);
    }
    CreatedPayment created = gateway.create(paymentId, payment.orderNumber(), payment.amountPaise(),
        shopProperties.siteUrl("/orders/" + payment.orderNumber() + "/result"));
    // Two requests at the same moment may both ask the provider; only the first page is kept, and both customers are
    // sent to it, so the payment that arrives is always one the shop knows.
    int saved = jdbcClient.sql("""
            update payments.payment
            set provider = cast(:provider as payments.payment_provider), provider_order_ref = :ref, checkout_url = :url,
                updated_at = now()
            where id = :id and checkout_url is null""")
        .param("provider", gateway.provider().name()).param("ref", created.providerOrderRef())
        .param("url", created.checkoutUrl()).param("id", paymentId).update();
    return saved == 1 ? created.checkoutUrl() : paymentStore.payment(paymentId).checkoutUrl();
  }

  @Override
  @Transactional(propagation = Propagation.NEVER)
  public void checkWithProvider(UUID paymentId) {
    onlinePayments.check(paymentId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void abandonOnline(UUID orderId, String note) {
    paymentStore.payments(orderId).stream().filter(p -> p.method() == PaymentMethod.ONLINE)
        .forEach(p -> onlinePayments.failed(p.id(), note));
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void codCollected(UUID orderId, UUID actorId) {
    changeCod(orderId, Set.of(PaymentStatus.PENDING), PaymentStatus.COLLECTED, null, actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void codNotCollected(UUID orderId, UUID actorId) {
    changeCod(orderId, Set.of(PaymentStatus.PENDING), PaymentStatus.NOT_COLLECTED, null, actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void codPendingAgain(UUID orderId, String note, UUID actorId) {
    Payment payment = cod(orderId);
    if (payment.refundedPaise() > 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    changeCod(payment, Set.of(PaymentStatus.COLLECTED, PaymentStatus.NOT_COLLECTED), PaymentStatus.PENDING, note, actorId);
  }

  private Payment cod(UUID orderId) {
    return paymentStore.payments(orderId).stream().filter(p -> p.method() == PaymentMethod.COD).findFirst()
        .map(p -> paymentStore.lockPayment(p.id())).orElseThrow(() -> new ApiException(ErrorCode.STATUS_CHANGED));
  }

  private void changeCod(UUID orderId, Set<PaymentStatus> from, PaymentStatus to, String note, UUID actorId) {
    changeCod(cod(orderId), from, to, note, actorId);
  }

  /** {@code payment} is locked; the update also checks its status, so a change made meanwhile is never overwritten. */
  private void changeCod(Payment payment, Set<PaymentStatus> from, PaymentStatus to, String note, UUID actorId) {
    if (!from.contains(payment.status())) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    int changed = jdbcClient.sql("""
            update payments.payment set status = cast(:to as payments.payment_status), updated_at = now()
            where id = :id and status = cast(:from as payments.payment_status)""")
        .param("to", to.name()).param("id", payment.id()).param("from", payment.status().name()).update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    paymentStore.addPaymentHistory(payment.id(), payment.status(), to, note, actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void codReceived(UUID paymentId, String reference, UUID actorId) {
    String ref = reference(reference, "reference");
    int changed = jdbcClient.sql("""
            update payments.payment
            set status = 'RECEIVED', reference = :reference, received_at = :now, updated_at = now()
            where id = :id and method = 'COD' and status = 'COLLECTED'""")
        .param("reference", ref).param("now", clock.instant().atOffset(ZoneOffset.UTC)).param("id", paymentId).update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    paymentStore.addPaymentHistory(paymentId, PaymentStatus.COLLECTED, PaymentStatus.RECEIVED, ref, actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public UUID refund(RefundRequest request) {
    return refunds.request(request);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void retryRefund(UUID refundId, UUID actorId) {
    refunds.retry(refundId, actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void refundSentByHand(UUID refundId, String transferReference, UUID actorId) {
    refunds.sentByHand(refundId, reference(transferReference, "transferReference"), actorId);
  }

  private static String reference(String text, String field) {
    String t = text == null ? "" : text.trim();
    if (t.isEmpty() || t.length() > 100) {
      throw ApiException.validation(List.of(new FieldError(field, t.isEmpty() ? "Enter the reference" : "At most 100 characters")));
    }
    return t;
  }
}

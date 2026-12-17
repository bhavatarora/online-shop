package com.shop.payments;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Methods that change something require an existing transaction, except the two that talk to the payment provider, which
 * refuse one. A change that does not fit the current status is answered with {@code STATUS_CHANGED}.
 */
public interface PaymentsApi {

  /** Switched on in the settings, and there is a payment provider. */
  boolean onlineOffered();

  boolean codOffered(long totalPaise);

  boolean codEnabled();

  List<Payment> payments(UUID orderId);

  List<Refund> refunds(UUID orderId);

  /** Of these payments, those the shop has the money of and that have no refund at all. */
  Set<UUID> paidWithoutRefund(Collection<UUID> paymentIds);

  /** A refund of the account that has not reached the customer yet. */
  boolean hasOpenRefunds(UUID accountId);

  /** An order's open attempt, or a new one if there is none. */
  UUID startOnline(UUID orderId, UUID accountId, String orderNumber, long amountPaise);

  UUID startCod(UUID orderId, UUID accountId, String orderNumber, long amountPaise);

  /** Money that came straight to the shop, such as a bank transfer for a phone order. */
  UUID recordDirect(
      UUID orderId, UUID accountId, String orderNumber, long amountPaise, String reference, UUID actorId);

  /** Talks to the provider: the address where the customer pays. Asking again gives the same one. */
  String paymentPage(UUID paymentId);

  /** Talks to the provider: was it paid? The customer coming back from the payment page proves nothing. */
  void checkWithProvider(UUID paymentId);

  /** The open attempt of a cancelled order. A payment can still arrive for it. Does nothing if there is none. */
  void abandonOnline(UUID orderId, String note);

  void codCollected(UUID orderId, UUID actorId);

  void codNotCollected(UUID orderId, UUID actorId);

  /** The parcel is sent again, or the delivery was entered by mistake. */
  void codPendingAgain(UUID orderId, String note, UUID actorId);

  /** The courier has paid the collected cash to the shop. */
  void codReceived(UUID paymentId, String reference, UUID actorId);

  /**
   * Asks for a refund of money the shop has. The amount is counted at once, so all refunds together can never be more
   * than the payment. The same {@code requestKey} gives the refund that already exists.
   */
  UUID refund(RefundRequest request);

  /**
   * @param requestKey fixed for what is refunded, such as {@code cancel:{orderId}}
   * @param sourceId   such as the return case, or null
   * @param approvedBy null if the system decided it
   */
  record RefundRequest(
      UUID paymentId, long amountPaise, RefundReason reason, String requestKey, UUID sourceId, UUID approvedBy) {}

  void retryRefund(UUID refundId, UUID actorId);

  /** For manual refunds, and for failed ones after the provider confirmed that it did not send the money. */
  void refundSentByHand(UUID refundId, String transferReference, UUID actorId);
}

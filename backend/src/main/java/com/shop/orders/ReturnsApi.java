package com.shop.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Returns of delivered orders, recorded by an admin when the customer reports a problem: RECORDED, APPROVED, RECEIVED,
 * ACCEPTED, or REJECTED with a reason from any of the first three. Accepting refunds the money; returned items never go
 * back to stock. Each change answers the number of the order. A return that does not fit its status gives
 * {@code STATUS_CHANGED}.
 */
public interface ReturnsApi {

  enum ReturnAction { approve, receive, accept, reject }

  record ReturnLine(UUID orderItemId, int quantity) {}

  /** {@code suggestedRefundPaise}: what accepting it would refund, unless the admin changes it. */
  record ReturnView(
      UUID id, ReturnStatus status, ReturnReason reason,
      @Schema(types = {"string", "null"}) String description,
      LocalDate reportedOn,
      @Schema(types = {"string", "null"}) String rejectionReason,
      List<ReturnLine> items, long suggestedRefundPaise, List<ReturnAction> allowedActions) {}

  List<ReturnView> returns(UUID orderId);

  /** The order was delivered under a policy that accepts returns, and not everything has been returned yet. */
  boolean canRecord(UUID orderId);

  /**
   * Only within the order's own policy: its reasons, and reported from the delivery day to {@code returnDays} later.
   * Otherwise {@code RETURN_NOT_ALLOWED}. The key is the ID of the return.
   *
   * @param description can be null
   */
  String record(
      String number, UUID key, ReturnReason reason, String description, LocalDate reportedOn, List<ReturnLine> items,
      UUID actorId);

  String approve(UUID returnId, UUID actorId);

  String receive(UUID returnId, UUID actorId);

  String reject(UUID returnId, String reason, UUID actorId);

  /** Refunds {@code refundPaise}, at most what is left of the payment. */
  String accept(UUID returnId, long refundPaise, UUID actorId);
}

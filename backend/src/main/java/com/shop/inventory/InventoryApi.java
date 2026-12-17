package com.shop.inventory;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * On hand is what is on the shelf; reserved is promised but not packed yet; available is the difference. The changing
 * methods require an existing transaction, so stock and order always change together.
 */
public interface InventoryApi {

  /**
   * Never below 0; variants without stock are in the answer with 0. With an account, what its own unpaid order holds
   * counts as available, because a new order replaces that one.
   */
  Map<UUID, Integer> available(Collection<UUID> variantIds, UUID accountId);

  /**
   * Holds all lines or none.
   *
   * @param replaceableBy the account whose next order may replace this reservation, or null
   * @return the ID for the other methods
   * @throws InsufficientStockException with every variant that is short
   */
  UUID reserve(UUID referenceId, UUID replaceableBy, List<StockLine> lines);

  /**
   * Like {@link #reserve}, but answers empty instead of throwing when something is short, so the caller's transaction can
   * go on, for example to refund a payment that came too late for the last item.
   */
  Optional<UUID> tryReserve(UUID referenceId, UUID replaceableBy, List<StockLine> lines);

  void confirm(UUID reservationId);

  void release(UUID reservationId);

  /** The items leave the shelf. */
  void pack(UUID reservationId);

  /** Only items that can be sold again; never more than were packed. */
  void returnToStock(UUID reservationId, List<StockLine> lines);
}

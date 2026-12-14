package com.shop.inventory.domain;

import com.shop.inventory.MovementType;
import com.shop.inventory.StockIntake;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.IdempotencyKey;
import com.shop.shared.Ids;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What an admin enters by hand: goods received, damaged items, and the result of counting the shelf. */
@Service
public class StockEntryService implements StockIntake {

  public static final int MAX_RECEIVED = 100_000;

  private final JdbcClient jdbcClient;
  private final BackInStock backInStock;

  StockEntryService(JdbcClient jdbcClient, BackInStock backInStock) {
    this.jdbcClient = jdbcClient;
    this.backInStock = backInStock;
  }

  public enum EntryType { RECEIVED, DAMAGED, COUNTED }

  public record Entry(EntryType type, Integer quantity, Integer expectedOnHand, String note) {}

  /** {@code available} is never below 0; on hand below reserved is a shortfall. */
  public record StockNumbers(int onHand, int reserved, int available) {
    static StockNumbers of(int onHand, int reserved) {
      return new StockNumbers(onHand, reserved, Math.max(0, onHand - reserved));
    }
  }

  private record SameRequest(UUID variantId, MovementType type, int quantity) {}

  @Transactional
  public StockNumbers add(UUID variantId, UUID requestId, Entry entry, UUID adminId) {
    String note = entry.note() == null || entry.note().isBlank() ? null : entry.note().trim();
    check(entry, note);
    MovementType type = MovementType.valueOf(entry.type().name());
    int quantity = entry.quantity();

    StockNumbers before = lock(variantId);
    SameRequest first = earlier(requestId);
    if (first != null) {
      IdempotencyKey.requireSameRequest(first, new SameRequest(variantId, type, quantity));
      return before;
    }

    int change = switch (entry.type()) {
      case RECEIVED -> quantity;
      case DAMAGED -> -quantity;
      case COUNTED -> quantity - before.onHand();
    };
    if (entry.type() == EntryType.DAMAGED && quantity > before.onHand()) {
      throw new ApiException(ErrorCode.NOT_ENOUGH_ON_HAND);
    }
    if (entry.type() == EntryType.COUNTED && entry.expectedOnHand() != before.onHand()) {
      throw new ApiException(ErrorCode.STOCK_CHANGED);
    }
    if ((long) before.onHand() + change > Integer.MAX_VALUE) {
      throw ApiException.validation(List.of(new FieldError("quantity", "The stock would be too large")));
    }
    int onHand = before.onHand() + change;
    jdbcClient.sql("update inventory.stock_level set on_hand = :onHand, updated_at = now() where variant_id = :variantId")
        .param("onHand", onHand).param("variantId", variantId).update();
    try {
      jdbcClient.sql("""
              insert into inventory.stock_movement
                (id, variant_id, type, change, on_hand_after, note, request_id, actor_id)
              values (:id, :variantId, cast(:type as inventory.movement_type), :change, :onHandAfter,
                      cast(:note as varchar), :requestId, cast(:adminId as uuid))""")
          .param("id", Ids.newId()).param("variantId", variantId).param("type", type.name()).param("change", change)
          .param("onHandAfter", onHand).param("note", note).param("requestId", requestId).param("adminId", adminId == null ? null : adminId.toString())
          .update();
    } catch (DuplicateKeyException e) {
      throw new ApiException(ErrorCode.KEY_REUSED); // at the same moment for another variant
    }
    backInStock.announceIfSo(variantId, before.onHand() - before.reserved(), onHand - before.reserved());
    return StockNumbers.of(onHand, before.reserved());
  }

  @Override
  @Transactional
  public void receive(UUID variantId, int quantity, String note) {
    add(variantId, Ids.newId(), new Entry(EntryType.RECEIVED, quantity, null, note), null);
  }

  private static void check(Entry entry, String note) {
    List<FieldError> errors = new ArrayList<>();
    if (entry.type() == null) {
      errors.add(new FieldError("type", "Choose what happened"));
    }
    int min = entry.type() == EntryType.COUNTED ? 0 : 1;
    if (entry.quantity() == null || entry.quantity() < min) {
      errors.add(new FieldError("quantity", "Enter a number from " + min));
    } else if (entry.type() == EntryType.RECEIVED && entry.quantity() > MAX_RECEIVED) {
      errors.add(new FieldError("quantity", "At most 1,00,000 at a time"));
    }
    if (entry.type() == EntryType.COUNTED && entry.expectedOnHand() == null) {
      errors.add(new FieldError("expectedOnHand", "Send the number that was shown"));
    }
    if (note == null && (entry.type() == EntryType.DAMAGED || entry.type() == EntryType.COUNTED)) {
      errors.add(new FieldError("note", "Enter a note"));
    } else if (note != null && note.length() > 200) {
      errors.add(new FieldError("note", "At most 200 characters"));
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
  }

  private StockNumbers lock(UUID variantId) {
    try {
      jdbcClient.sql("""
              insert into inventory.stock_level (variant_id, on_hand, reserved) values (:variantId, 0, 0)
              on conflict (variant_id) do nothing""")
          .param("variantId", variantId).update();
    } catch (DataIntegrityViolationException e) {
      throw ApiException.notFound(); // no such variant
    }
    return jdbcClient.sql("select on_hand, reserved from inventory.stock_level where variant_id = :variantId for update")
        .param("variantId", variantId)
        .query((rs, i) -> StockNumbers.of(rs.getInt("on_hand"), rs.getInt("reserved"))).single();
  }

  /** The quantity the admin typed, worked out from the movement it led to. */
  private SameRequest earlier(UUID requestId) {
    return jdbcClient.sql("""
            select variant_id, cast(type as text) as type, change, on_hand_after from inventory.stock_movement
            where request_id = :requestId""")
        .param("requestId", requestId)
        .query((rs, i) -> {
          MovementType type = MovementType.valueOf(rs.getString("type"));
          int quantity = type == MovementType.COUNTED ? rs.getInt("on_hand_after") : Math.abs(rs.getInt("change"));
          return new SameRequest(rs.getObject("variant_id", UUID.class), type, quantity);
        })
        .optional().orElse(null);
  }
}

package com.shop.inventory.domain;

import com.shop.inventory.InsufficientStockException;
import com.shop.inventory.InventoryApi;
import com.shop.inventory.MovementType;
import com.shop.inventory.StockLine;
import com.shop.shared.ApiException;
import com.shop.shared.CurrentUser;
import com.shop.shared.ErrorCode;
import com.shop.shared.Ids;
import com.shop.shared.LoggedInUser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every change is one UPDATE that checks and changes the number together, so simultaneous buyers cannot both get the
 * last item. Stock rows are always changed in the order of their variant ID, so two transactions cannot wait for each
 * other.
 */
@Service
class StockService implements InventoryApi {

  private final JdbcClient jdbcClient;
  private final BackInStock backInStock;

  StockService(JdbcClient jdbcClient, BackInStock backInStock) {
    this.jdbcClient = jdbcClient;
    this.backInStock = backInStock;
  }

  private record Reserved(UUID variantId, UUID referenceId, int quantity) {}

  private record Level(int onHand, int reserved) {
    int available() {
      return onHand - reserved;
    }
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, Integer> available(Collection<UUID> variantIds, UUID accountId) {
    Map<UUID, Integer> result = new HashMap<>();
    if (variantIds.isEmpty()) {
      return result;
    }
    variantIds.forEach(id -> result.put(id, 0));
    jdbcClient.sql("""
            select s.variant_id,
                   greatest(0, s.on_hand - s.reserved + coalesce((
                     select sum(r.quantity) from inventory.stock_reservation r
                     where r.variant_id = s.variant_id and r.status = 'HELD'
                       and r.replaceable_by = cast(:accountId as uuid)), 0)) as available
            from inventory.stock_level s
            where s.variant_id in (:ids)""")
        .param("accountId", accountId == null ? null : accountId.toString())
        .param("ids", result.keySet())
        .query(rs -> {
          result.put(rs.getObject("variant_id", UUID.class), rs.getInt("available"));
        });
    return result;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public UUID reserve(UUID referenceId, UUID replaceableBy, List<StockLine> lines) {
    Map<String, StockLine> ordered = inOrder(lines);
    List<UUID> missing = hold(ordered);
    if (!missing.isEmpty()) {
      throw new InsufficientStockException(missing);
    }
    return record(referenceId, replaceableBy, ordered);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public Optional<UUID> tryReserve(UUID referenceId, UUID replaceableBy, List<StockLine> lines) {
    Map<String, StockLine> ordered = inOrder(lines);
    return hold(ordered).isEmpty() ? Optional.of(record(referenceId, replaceableBy, ordered)) : Optional.empty();
  }

  /**
   * Holds every line, or none: the variants that are short, after giving back what was held of the others, so the
   * transaction can go on either way.
   */
  private List<UUID> hold(Map<String, StockLine> ordered) {
    if (ordered.isEmpty()) {
      throw new IllegalArgumentException("Nothing to reserve");
    }
    List<UUID> missing = new ArrayList<>();
    List<StockLine> held = new ArrayList<>();
    for (StockLine line : ordered.values()) {
      int changed = jdbcClient.sql("""
              update inventory.stock_level set reserved = reserved + :quantity, updated_at = now()
              where variant_id = :variantId and on_hand - reserved >= :quantity""")
          .param("quantity", line.quantity()).param("variantId", line.variantId()).update();
      if (changed == 0) {
        missing.add(line.variantId());
      } else {
        held.add(line);
      }
    }
    if (!missing.isEmpty()) {
      for (StockLine line : held) {
        jdbcClient.sql("update inventory.stock_level set reserved = reserved - :quantity, updated_at = now() where variant_id = :variantId")
            .param("quantity", line.quantity()).param("variantId", line.variantId()).update();
      }
    }
    return missing;
  }

  private UUID record(UUID referenceId, UUID replaceableBy, Map<String, StockLine> ordered) {
    UUID reservationId = Ids.newId();
    for (StockLine line : ordered.values()) {
      jdbcClient.sql("""
              insert into inventory.stock_reservation
                (reservation_id, variant_id, reference_id, replaceable_by, quantity, status)
              values (:id, :variantId, :referenceId, cast(:replaceableBy as uuid), :quantity, 'HELD')""")
          .param("id", reservationId).param("variantId", line.variantId()).param("referenceId", referenceId)
          .param("replaceableBy", replaceableBy == null ? null : replaceableBy.toString())
          .param("quantity", line.quantity()).update();
    }
    return reservationId;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void confirm(UUID reservationId) {
    changeStatus(reservationId, "'HELD'", "CONFIRMED");
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void release(UUID reservationId) {
    for (Reserved r : changeStatus(reservationId, "'HELD', 'CONFIRMED'", "RELEASED")) {
      Level after = jdbcClient.sql("""
              update inventory.stock_level set reserved = reserved - :quantity, updated_at = now()
              where variant_id = :variantId returning on_hand, reserved""")
          .param("quantity", r.quantity()).param("variantId", r.variantId())
          .query((rs, i) -> new Level(rs.getInt("on_hand"), rs.getInt("reserved"))).single();
      backInStock.announceIfSo(r.variantId(), after.available() - r.quantity(), after.available());
    }
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void pack(UUID reservationId) {
    for (Reserved r : changeStatus(reservationId, "'CONFIRMED'", "PACKED")) {
      int onHand = jdbcClient.sql("""
              update inventory.stock_level
              set on_hand = on_hand - :quantity, reserved = reserved - :quantity, updated_at = now()
              where variant_id = :variantId and on_hand >= :quantity returning on_hand""")
          .param("quantity", r.quantity()).param("variantId", r.variantId())
          .query(Integer.class).optional().orElseThrow(() -> new ApiException(ErrorCode.NOT_ENOUGH_ON_HAND));
      addMovement(r.variantId(), MovementType.PACKED, -r.quantity(), onHand, r.referenceId());
    }
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void returnToStock(UUID reservationId, List<StockLine> lines) {
    Map<String, StockLine> ordered = inOrder(lines);
    Map<String, UUID> references = new HashMap<>();
    ordered.forEach((key, line) -> references.put(key, jdbcClient.sql("""
            update inventory.stock_reservation
            set returned_quantity = returned_quantity + :quantity, updated_at = now()
            where reservation_id = :id and variant_id = :variantId and status = 'PACKED'
              and returned_quantity + :quantity <= quantity
            returning reference_id""")
        .param("quantity", line.quantity()).param("id", reservationId).param("variantId", line.variantId())
        .query(UUID.class).optional().orElseThrow(() -> new ApiException(ErrorCode.STATUS_CHANGED))));
    ordered.forEach((key, line) -> {
      Level after = jdbcClient.sql("""
              update inventory.stock_level set on_hand = on_hand + :quantity, updated_at = now()
              where variant_id = :variantId returning on_hand, reserved""")
          .param("quantity", line.quantity()).param("variantId", line.variantId())
          .query((rs, i) -> new Level(rs.getInt("on_hand"), rs.getInt("reserved"))).single();
      addMovement(line.variantId(), MovementType.RETURNED, line.quantity(), after.onHand(), references.get(key));
      backInStock.announceIfSo(line.variantId(), after.available() - line.quantity(), after.available());
    });
  }

  private List<Reserved> changeStatus(UUID reservationId, String from, String to) {
    List<Reserved> changed = new ArrayList<>(jdbcClient.sql("""
            update inventory.stock_reservation
            set status = cast(:to as inventory.reservation_status), updated_at = now()
            where reservation_id = :id and status in (%s)
            returning variant_id, reference_id, quantity""".formatted(from))
        .param("to", to).param("id", reservationId)
        .query((rs, i) -> new Reserved(rs.getObject("variant_id", UUID.class),
            rs.getObject("reference_id", UUID.class), rs.getInt("quantity")))
        .list());
    if (changed.isEmpty()) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    changed.sort((a, b) -> a.variantId().toString().compareTo(b.variantId().toString()));
    return changed;
  }

  private void addMovement(UUID variantId, MovementType type, int change, int onHandAfter, UUID referenceId) {
    jdbcClient.sql("""
            insert into inventory.stock_movement
              (id, variant_id, type, change, on_hand_after, reference_id, actor_id)
            values (:id, :variantId, cast(:type as inventory.movement_type), :change, :onHandAfter, :referenceId,
                    cast(:actorId as uuid))""")
        .param("id", Ids.newId()).param("variantId", variantId).param("type", type.name()).param("change", change)
        .param("onHandAfter", onHandAfter).param("referenceId", referenceId)
        .param("actorId", CurrentUser.get().map(LoggedInUser::userId).map(UUID::toString).orElse(null))
        .update();
  }

  /** Lines of the same variant are added up. Sorted as text, because Java compares UUIDs differently from PostgreSQL. */
  private static Map<String, StockLine> inOrder(List<StockLine> lines) {
    Map<String, StockLine> ordered = new TreeMap<>();
    for (StockLine line : lines) {
      ordered.merge(line.variantId().toString(), line,
          (a, b) -> new StockLine(a.variantId(), Math.addExact(a.quantity(), b.quantity())));
    }
    return ordered;
  }
}

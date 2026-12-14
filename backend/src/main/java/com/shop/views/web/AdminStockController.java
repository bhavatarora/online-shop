package com.shop.views.web;

import com.shop.catalogue.AdminSearch;
import com.shop.inventory.MovementType;
import com.shop.inventory.ReservationStatus;
import com.shop.shared.ApiException;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/stock")
@Tag(name = "Admin: stock")
class AdminStockController {

  private final JdbcClient jdbcClient;

  AdminStockController(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  enum StockFilter { ALL, OUT_OF_STOCK, SHORTFALL }

  record StockRow(
      UUID variantId, UUID productId, String productName,
      @Schema(types = {"string", "null"}) String size,
      @Schema(types = {"string", "null"}) String colour,
      @Schema(types = {"string", "null"}) String sku,
      int onHand, int reserved, int available, int waitingCustomers) {}

  record StockMovement(
      Instant at, MovementType type, int change, int onHandAfter,
      @Schema(types = {"string", "null"}) String note,
      @Schema(types = {"string", "null"}) String orderNumber,
      String actorName) {}

  record StockReservation(
      @Schema(types = {"string", "null"}) String orderNumber, int quantity, ReservationStatus status, Instant at) {}

  /** Variants switched off are listed only while there is stock to deal with. No stock row means zero. */
  private static final String FROM = """
      from catalogue.product_variant v
      join catalogue.product p on p.id = v.product_id
      left join catalogue.product_option size on size.id = v.size_id
      left join catalogue.product_option colour on colour.id = v.colour_id
      left join inventory.stock_level s on s.variant_id = v.id
      where (v.active or s.on_hand > 0 or s.reserved > 0)
      """;

  @GetMapping
  @Operation(summary = "Stock of every variant by product name; search by words or SKU")
  @Transactional(readOnly = true)
  public Page<StockRow> stock(
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "ALL") StockFilter filter,
      @RequestParam(required = false) Integer page) {
    PageQuery query = PageQuery.of(page, PageQuery.ADMIN_SIZE);
    AdminSearch search = AdminSearch.of(q, "lower(v.sku) like :sku escape '\\'");
    String from = FROM + " and " + search.condition() + switch (filter) {
      case ALL -> "";
      case OUT_OF_STOCK -> " and coalesce(s.on_hand - s.reserved, 0) <= 0";
      case SHORTFALL -> " and s.on_hand < s.reserved";
    };
    long total = jdbcClient.sql("select count(*) " + from).params(search.params()).query(Long.class).single();
    List<StockRow> rows = jdbcClient.sql("""
            select v.id, p.id as product_id, p.name, size.value as size, colour.value as colour, v.sku,
                   coalesce(s.on_hand, 0) as on_hand, coalesce(s.reserved, 0) as reserved,
                   greatest(0, coalesce(s.on_hand - s.reserved, 0)) as available,
                   (select count(*) from notification.stock_alert a
                    where a.variant_id = v.id and a.status = 'WAITING') as waiting
            """ + from + """
             order by lower(p.name), p.id, size.sort_order, colour.sort_order, v.id
            limit :limit offset :offset""")
        .params(search.params()).param("limit", query.size()).param("offset", query.offset())
        .query((rs, i) -> new StockRow(rs.getObject("id", UUID.class), rs.getObject("product_id", UUID.class),
            rs.getString("name"), rs.getString("size"), rs.getString("colour"), rs.getString("sku"),
            rs.getInt("on_hand"), rs.getInt("reserved"), rs.getInt("available"), rs.getInt("waiting")))
        .list();
    return Page.of(rows, query, total);
  }

  @GetMapping("/{variantId}/movements")
  @Operation(summary = "Every change of the number on hand, newest first")
  @Transactional(readOnly = true)
  public Page<StockMovement> movements(@PathVariable UUID variantId, @RequestParam(required = false) Integer page) {
    requireVariant(variantId);
    PageQuery query = PageQuery.of(page, PageQuery.ADMIN_SIZE);
    long total = jdbcClient.sql("select count(*) from inventory.stock_movement where variant_id = :id")
        .param("id", variantId).query(Long.class).single();
    List<StockMovement> rows = jdbcClient.sql("""
            select m.created_at, cast(m.type as text) as type, m.change, m.on_hand_after, m.note, o.order_number,
                   coalesce(actor.name, actor.contact_email, 'System') as actor_name
            from inventory.stock_movement m
            left join orders.customer_order o on o.id = m.reference_id
            left join identity.app_user actor_user on actor_user.id = m.actor_id
            left join customer.account actor on actor.id = actor_user.account_id
            where m.variant_id = :id
            order by m.id desc limit :limit offset :offset""")
        .param("id", variantId).param("limit", query.size()).param("offset", query.offset())
        .query((rs, i) -> new StockMovement(rs.getTimestamp("created_at").toInstant(),
            MovementType.valueOf(rs.getString("type")), rs.getInt("change"), rs.getInt("on_hand_after"),
            rs.getString("note"), rs.getString("order_number"), rs.getString("actor_name")))
        .list();
    return Page.of(rows, query, total);
  }

  @GetMapping("/{variantId}/reservations")
  @Operation(summary = "Orders waiting for this item, oldest first, at most 100")
  @Transactional(readOnly = true)
  public List<StockReservation> reservations(@PathVariable UUID variantId) {
    requireVariant(variantId);
    return jdbcClient.sql("""
            select o.order_number, r.quantity, cast(r.status as text) as status, r.created_at
            from inventory.stock_reservation r
            left join orders.customer_order o on o.id = r.reference_id
            where r.variant_id = :id and r.status in ('HELD', 'CONFIRMED')
            order by r.created_at, r.reservation_id limit 100""")
        .param("id", variantId)
        .query((rs, i) -> new StockReservation(rs.getString("order_number"), rs.getInt("quantity"),
            ReservationStatus.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  private void requireVariant(UUID variantId) {
    boolean exists = jdbcClient.sql("select exists (select 1 from catalogue.product_variant where id = :id)")
        .param("id", variantId).query(Boolean.class).single();
    if (!exists) {
      throw ApiException.notFound();
    }
  }
}

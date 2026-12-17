package com.shop.cart.domain;

import com.shop.cart.Cart;
import com.shop.cart.Cart.CartItem;
import com.shop.cart.Cart.CartProblem;
import com.shop.cart.CartApi;
import com.shop.cart.CartLine;
import com.shop.catalogue.CatalogueApi;
import com.shop.inventory.InventoryApi;
import com.shop.shared.AccountLock;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** One cart per account. Every statement names the account, so a customer can only reach their own cart. */
@Service
public class CartService implements CartApi {

  public static final int MAX_ITEMS = 50;
  public static final int MAX_EACH = 10;

  private final JdbcClient jdbcClient;
  private final CatalogueApi catalogueApi;
  private final InventoryApi inventoryApi;
  private final AccountLock accountLock;

  CartService(JdbcClient jdbcClient, CatalogueApi catalogueApi, InventoryApi inventoryApi, AccountLock accountLock) {
    this.jdbcClient = jdbcClient;
    this.catalogueApi = catalogueApi;
    this.inventoryApi = inventoryApi;
    this.accountLock = accountLock;
  }

  @Override
  @Transactional(readOnly = true)
  public Cart cart(UUID accountId) {
    return priced(lines(accountId), accountId);
  }

  /** The cart of a visitor, which only their browser keeps. */
  @Transactional(readOnly = true)
  public Cart preview(List<CartLine> lines) {
    return priced(usable(lines), null);
  }

  /** Adds the item or sets its quantity. Only the limits are checked here; the cart shows problems with the stock. */
  @Transactional
  public Cart setQuantity(UUID accountId, UUID variantId, int quantity) {
    if (quantity < 1 || quantity > MAX_EACH) {
      throw ApiException.validation(List.of(new FieldError("quantity", "From 1 to " + MAX_EACH)));
    }
    if (catalogueApi.items(List.of(variantId)).isEmpty()) {
      throw ApiException.notFound();
    }
    accountLock.lock(accountId); // two browser tabs cannot pass the limit together
    List<CartLine> saved = lines(accountId);
    if (saved.size() >= MAX_ITEMS && saved.stream().noneMatch(l -> l.variantId().equals(variantId))) {
      throw ApiException.validation(List.of(new FieldError("variantId", "At most " + MAX_ITEMS + " different items")));
    }
    save(accountId, variantId, quantity);
    return cart(accountId);
  }

  @Transactional
  public Cart remove(UUID accountId, UUID variantId) {
    jdbcClient.sql("delete from cart.cart_item where account_id = :accountId and variant_id = :variantId")
        .param("accountId", accountId).param("variantId", variantId).update();
    return cart(accountId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void clear(UUID accountId) {
    jdbcClient.sql("delete from cart.cart_item where account_id = :accountId").param("accountId", accountId).update();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void removeOrdered(UUID accountId, Collection<UUID> variantIds) {
    if (!variantIds.isEmpty()) {
      jdbcClient.sql("delete from cart.cart_item where account_id = :accountId and variant_id in (:ids)")
          .param("accountId", accountId).param("ids", variantIds).update();
    }
  }

  /**
   * Adds what the customer collected before logging in. The larger quantity counts, so merging the same lines again
   * changes nothing.
   */
  @Transactional
  public Cart merge(UUID accountId, List<CartLine> lines) {
    accountLock.lock(accountId);
    Map<UUID, Integer> saved = new LinkedHashMap<>();
    lines(accountId).forEach(l -> saved.put(l.variantId(), l.quantity()));
    List<CartLine> usable = usable(lines);
    var known = catalogueApi.items(usable.stream().map(CartLine::variantId).toList());
    for (CartLine line : usable) {
      Integer before = saved.get(line.variantId());
      boolean fits = before != null || saved.size() < MAX_ITEMS;
      if (fits && known.containsKey(line.variantId()) && (before == null || before < line.quantity())) {
        save(accountId, line.variantId(), line.quantity());
        saved.put(line.variantId(), line.quantity());
      }
    }
    return cart(accountId);
  }

  /** The browser's copy can hold anything: repeated items, impossible quantities, far too many lines. */
  private static List<CartLine> usable(List<CartLine> lines) {
    Map<UUID, CartLine> usable = new LinkedHashMap<>();
    for (CartLine line : lines) {
      if (line == null || line.variantId() == null || line.quantity() < 1) {
        continue;
      }
      if (usable.size() == MAX_ITEMS && !usable.containsKey(line.variantId())) {
        continue;
      }
      usable.merge(line.variantId(), new CartLine(line.variantId(), Math.min(line.quantity(), MAX_EACH)),
          (a, b) -> a.quantity() >= b.quantity() ? a : b);
    }
    return List.copyOf(usable.values());
  }

  private List<CartLine> lines(UUID accountId) {
    return jdbcClient.sql("""
            select variant_id, quantity from cart.cart_item where account_id = :accountId
            order by created_at, variant_id""")
        .param("accountId", accountId)
        .query((rs, i) -> new CartLine(rs.getObject("variant_id", UUID.class), rs.getInt("quantity"))).list();
  }

  private void save(UUID accountId, UUID variantId, int quantity) {
    // clock_timestamp() goes on within a transaction, so merged items keep their order.
    jdbcClient.sql("""
            insert into cart.cart_item (account_id, variant_id, quantity, created_at)
            values (:accountId, :variantId, :quantity, clock_timestamp())
            on conflict (account_id, variant_id) do update set quantity = excluded.quantity, updated_at = now()""")
        .param("accountId", accountId).param("variantId", variantId).param("quantity", quantity).update();
  }

  private Cart priced(List<CartLine> lines, UUID accountId) {
    List<UUID> ids = lines.stream().map(CartLine::variantId).toList();
    Map<UUID, CatalogueApi.Item> products = catalogueApi.items(ids);
    Map<UUID, Integer> available = inventoryApi.available(ids, accountId);
    List<CartItem> items = new ArrayList<>(lines.stream()
        .map(l -> item(products.get(l.variantId()), l.quantity(), available.getOrDefault(l.variantId(), 0)))
        .filter(Objects::nonNull).toList());
    long total = items.stream().filter(CartItem::canBeBought).mapToLong(i -> i.pricePaise() * i.quantity()).sum();
    return new Cart(items, total, !items.isEmpty() && items.stream().allMatch(i -> i.problem() == null));
  }

  private static CartItem item(CatalogueApi.Item p, int quantity, int available) {
    if (p == null) {
      return null; // a visitor's browser may name an item that never existed
    }
    CartProblem problem = !p.sold() ? CartProblem.NOT_SOLD
        : available == 0 ? CartProblem.OUT_OF_STOCK
        : available < quantity ? CartProblem.NOT_ENOUGH
        : null;
    return new CartItem(p.variantId(), p.slug(), p.name(), p.size(), p.colour(), p.photo(), p.mrpPaise(), p.pricePaise(),
        quantity, p.sold() ? Math.min(MAX_EACH, available) : 0, problem);
  }
}

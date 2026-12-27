package com.shop.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.shop.ShopTest;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.Ids;
import com.shop.shared.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@ShopTest
@RecordApplicationEvents
class InventoryApiTest {

  @Autowired InventoryApi inventoryApi;
  @Autowired JdbcClient jdbcClient;
  @Autowired TransactionTemplate transactionTemplate;
  @Autowired ApplicationEvents applicationEvents;

  UUID shirt;
  UUID bottle;

  @BeforeEach
  void createTwoVariants() {
    shirt = variant("shirt", 10);
    bottle = variant("bottle", 5);
  }

  @AfterEach
  void cleanUp() {
    jdbcClient.sql("delete from inventory.stock_movement").update();
    jdbcClient.sql("delete from inventory.stock_reservation").update();
    jdbcClient.sql("delete from inventory.stock_level").update();
    jdbcClient.sql("delete from catalogue.product_variant").update();
    jdbcClient.sql("delete from catalogue.product").update();
  }

  private UUID variant(String name, int onHand) {
    UUID product = Ids.newId();
    UUID variant = Ids.newId();
    jdbcClient.sql("""
            insert into catalogue.product (id, name, slug, description, keywords, search_text, mrp_paise,
              discount_percent, price_paise, status, version, updated_by)
            values (:id, :name, :name, 'x', '', :name, 10000, 0, 10000, 'PUBLISHED', 0, :id)""")
        .param("id", product).param("name", name).update();
    jdbcClient.sql("insert into catalogue.product_variant (id, product_id, active) values (:id, :product, true)")
        .param("id", variant).param("product", product).update();
    jdbcClient.sql("insert into inventory.stock_level (variant_id, on_hand, reserved) values (:id, :onHand, 0)")
        .param("id", variant).param("onHand", onHand).update();
    jdbcClient.sql("""
            insert into inventory.stock_movement (id, variant_id, type, change, on_hand_after)
            values (:id, :variant, 'RECEIVED', :onHand, :onHand)""")
        .param("id", Ids.newId()).param("variant", variant).param("onHand", onHand).update();
    return variant;
  }

  private UUID reserve(UUID replaceableBy, StockLine... lines) {
    return transactionTemplate.execute(tx -> inventoryApi.reserve(Ids.newId(), replaceableBy, List.of(lines)));
  }

  private void inTransaction(Runnable action) {
    transactionTemplate.executeWithoutResult(tx -> action.run());
  }

  private String level(UUID variant) {
    return jdbcClient.sql("select on_hand || '/' || reserved from inventory.stock_level where variant_id = :id")
        .param("id", variant).query(String.class).single();
  }

  private int available(UUID variant, UUID account) {
    return inventoryApi.available(List.of(variant), account).get(variant);
  }

  /** Reserved is the sum of the active reservations; on hand is the sum of the movements. */
  private void assertNumbersAddUp() {
    List<String> wrong = jdbcClient.sql("""
            select s.variant_id || ': ' || s.on_hand || '/' || s.reserved from inventory.stock_level s
            where s.reserved <> (select coalesce(sum(r.quantity), 0) from inventory.stock_reservation r
                                 where r.variant_id = s.variant_id and r.status in ('HELD', 'CONFIRMED'))
               or s.on_hand <> (select coalesce(sum(m.change), 0) from inventory.stock_movement m
                                where m.variant_id = s.variant_id)""")
        .query(String.class).list();
    assertThat(wrong).isEmpty();
  }

  @Test
  void fiftyBuyersOfTheLastItemAndOneWins() throws Exception {
    UUID last = variant("last", 1);
    CountDownLatch start = new CountDownLatch(1);
    int won = 0;
    int lost = 0;
    try (var pool = Executors.newFixedThreadPool(50)) {
      List<Future<Boolean>> buyers = new ArrayList<>();
      for (int i = 0; i < 50; i++) {
        buyers.add(pool.submit(() -> {
          start.await();
          return TenantContext.call(TenantContext.DEFAULT_TENANT, () -> {
            try {
              reserve(null, new StockLine(last, 1));
              return true;
            } catch (InsufficientStockException e) {
              return false;
            }
          });
        }));
      }
      start.countDown();
      for (Future<Boolean> buyer : buyers) {
        if (buyer.get()) {
          won++;
        } else {
          lost++;
        }
      }
    }
    assertThat(won).isEqualTo(1);
    assertThat(lost).isEqualTo(49);
    assertThat(level(last)).isEqualTo("1/1");
    assertNumbersAddUp();
  }

  @Test
  void fromReservedToPackedAndPartlyBack() {
    UUID reservation = reserve(null, new StockLine(shirt, 3), new StockLine(bottle, 1));
    assertThat(level(shirt)).isEqualTo("10/3");
    assertThat(available(shirt, null)).isEqualTo(7);

    inTransaction(() -> inventoryApi.confirm(reservation));
    assertThat(level(shirt)).isEqualTo("10/3");
    inTransaction(() -> inventoryApi.pack(reservation));
    assertThat(level(shirt)).isEqualTo("7/0");
    assertThat(level(bottle)).isEqualTo("4/0");

    inTransaction(() -> inventoryApi.returnToStock(reservation, List.of(new StockLine(shirt, 2))));
    assertThat(level(shirt)).isEqualTo("9/0");
    // Only 3 were packed, so after 2 at most 1 can still come back.
    assertStatusChanged(() -> inventoryApi.returnToStock(reservation, List.of(new StockLine(shirt, 2))));
    inTransaction(() -> inventoryApi.returnToStock(reservation, List.of()));
    assertThat(level(shirt)).isEqualTo("9/0");
    assertNumbersAddUp();
  }

  @Test
  void holdsAllLinesOrNoneAndNamesEveryShortItem() {
    UUID none = variant("none", 1);
    assertThatThrownBy(() -> reserve(null, new StockLine(shirt, 1), new StockLine(bottle, 6), new StockLine(none, 2)))
        .isInstanceOfSatisfying(InsufficientStockException.class, e ->
            assertThat(((InsufficientStockException.Details) e.details()).variantIds())
                .containsExactlyInAnyOrder(bottle, none));
    assertThat(level(shirt)).isEqualTo("10/0");
    assertThat(jdbcClient.sql("select count(*) from inventory.stock_reservation").query(Long.class).single()).isZero();
  }

  @Test
  void linesOfTheSameItemAreAddedUp() {
    assertThatThrownBy(() -> reserve(null, new StockLine(bottle, 3), new StockLine(bottle, 3)))
        .isInstanceOf(InsufficientStockException.class);
    reserve(null, new StockLine(bottle, 3), new StockLine(bottle, 2));
    assertThat(level(bottle)).isEqualTo("5/5");
    assertNumbersAddUp();
  }

  @Test
  void eachStepWorksOnlyOnce() {
    UUID reservation = reserve(null, new StockLine(shirt, 2));
    assertStatusChanged(() -> inventoryApi.pack(reservation)); // not confirmed yet
    inTransaction(() -> inventoryApi.confirm(reservation));
    assertStatusChanged(() -> inventoryApi.confirm(reservation));
    inTransaction(() -> inventoryApi.release(reservation));
    assertStatusChanged(() -> inventoryApi.release(reservation));
    assertStatusChanged(() -> inventoryApi.pack(reservation));
    assertStatusChanged(() -> inventoryApi.confirm(UUID.randomUUID()));
    assertThat(level(shirt)).isEqualTo("10/0");
    assertNumbersAddUp();
  }

  private void assertStatusChanged(Runnable action) {
    assertThatThrownBy(() -> inTransaction(action))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.STATUS_CHANGED));
  }

  @Test
  void aShortfallCannotBePacked() {
    UUID reservation = reserve(null, new StockLine(bottle, 5));
    inTransaction(() -> inventoryApi.confirm(reservation));
    jdbcClient.sql("update inventory.stock_level set on_hand = 4 where variant_id = :id").param("id", bottle).update();
    assertThat(available(bottle, null)).isZero(); // not -1
    assertThatThrownBy(() -> inTransaction(() -> inventoryApi.pack(reservation)))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_ENOUGH_ON_HAND));
    assertThat(level(bottle)).isEqualTo("4/5");
  }

  @Test
  void aCustomerIsNotBlockedByTheirOwnUnpaidOrder() {
    UUID ravi = UUID.randomUUID();
    UUID unpaid = reserve(ravi, new StockLine(bottle, 5));
    assertThat(available(bottle, ravi)).isEqualTo(5);
    assertThat(available(bottle, UUID.randomUUID())).isZero();
    assertThat(available(bottle, null)).isZero();
    inTransaction(() -> inventoryApi.confirm(unpaid)); // paid: now it is really gone
    assertThat(available(bottle, ravi)).isZero();
  }

  @Test
  void noStockRowMeansZero() {
    UUID unknown = UUID.randomUUID();
    assertThat(inventoryApi.available(List.of(unknown, shirt), null)).isEqualTo(Map.of(unknown, 0, shirt, 10));
    assertThat(inventoryApi.available(List.of(), null)).isEmpty();
  }

  @Test
  void announcesAnItemThatIsBackInStock() {
    UUID all = reserve(null, new StockLine(bottle, 5));
    UUID some = reserve(null, new StockLine(shirt, 5));
    inTransaction(() -> inventoryApi.release(some)); // 5 shirts were available all the time
    assertThat(applicationEvents.stream(VariantBackInStock.class)).isEmpty();
    inTransaction(() -> inventoryApi.release(all));
    assertThat(applicationEvents.stream(VariantBackInStock.class)).containsExactly(new VariantBackInStock(bottle));
  }

  @Test
  void changesNeedATransaction() {
    assertThatThrownBy(() -> inventoryApi.reserve(Ids.newId(), null, List.of(new StockLine(shirt, 1))))
        .isInstanceOf(IllegalTransactionStateException.class);
    assertThatThrownBy(() -> inventoryApi.release(Ids.newId())).isInstanceOf(IllegalTransactionStateException.class);
  }

  @Test
  void theNumbersAddUpAfterManySimultaneousOrders() throws Exception {
    try (var pool = Executors.newFixedThreadPool(8)) {
      List<Callable<Void>> customers = new ArrayList<>();
      for (int c = 0; c < 8; c++) {
        Random random = new Random(c);
        customers.add(() -> TenantContext.call(TenantContext.DEFAULT_TENANT, () -> {
          for (int i = 0; i < 40; i++) {
            // In both orders, which would deadlock if the rows were not always changed in the same order.
            StockLine first = new StockLine(random.nextBoolean() ? shirt : bottle, 1 + random.nextInt(2));
            StockLine second = new StockLine(first.variantId().equals(shirt) ? bottle : shirt, 1);
            UUID reservation;
            try {
              reservation = reserve(null, first, second);
            } catch (InsufficientStockException e) {
              continue;
            }
            if (random.nextInt(3) == 0) {
              inTransaction(() -> inventoryApi.release(reservation));
              continue;
            }
            inTransaction(() -> inventoryApi.confirm(reservation));
            inTransaction(() -> inventoryApi.pack(reservation));
            if (random.nextInt(4) > 0) {
              inTransaction(() -> inventoryApi.returnToStock(reservation, List.of(second, first)));
            }
          }
          return null;
        }));
      }
      for (Future<Void> f : pool.invokeAll(customers)) {
        f.get();
      }
    }
    assertNumbersAddUp();
    assertThat(level(shirt)).endsWith("/0");
    assertThat(level(bottle)).endsWith("/0");
  }

  @Test
  void tryingToReserveTooMuchAnswersEmptyAndGivesBackWhatItHeld() {
    UUID none = variant("none", 1);
    java.util.Optional<UUID> reservation = transactionTemplate.execute(tx ->
        inventoryApi.tryReserve(Ids.newId(), null, List.of(new StockLine(shirt, 2), new StockLine(none, 2))));
    assertThat(reservation).isEmpty();
    assertThat(level(shirt)).isEqualTo("10/0"); // what was held of the shirt is back, in the same transaction
    assertThat(jdbcClient.sql("select count(*) from inventory.stock_reservation").query(Long.class).single()).isZero();
    java.util.Optional<UUID> enough = transactionTemplate.execute(tx ->
        inventoryApi.tryReserve(Ids.newId(), null, List.of(new StockLine(shirt, 2))));
    assertThat(enough).isPresent();
    assertThat(level(shirt)).isEqualTo("10/2");
    assertNumbersAddUp();
  }
}

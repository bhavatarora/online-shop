package com.shop.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Unit tests for the shared helpers (no database). */
class SharedCodeTest {

  @Test
  void idsAreVersion7AndCarryTheTime() {
    long before = System.currentTimeMillis();
    UUID id = Ids.newId();
    long after = System.currentTimeMillis();
    assertThat(id.version()).isEqualTo(7);
    assertThat(id.variant()).isEqualTo(2);
    assertThat(Ids.millisOf(id)).isBetween(before, after + 1);
  }

  @Test
  void idsIncreaseAndNeverRepeat() {
    List<UUID> ids = new ArrayList<>();
    for (int i = 0; i < 20_000; i++) {
      ids.add(Ids.newId());
    }
    for (int i = 1; i < ids.size(); i++) {
      // Compare as unsigned text, the way PostgreSQL sorts uuid values.
      assertThat(ids.get(i).toString()).isGreaterThan(ids.get(i - 1).toString());
    }
    assertThat(new HashSet<>(ids)).hasSize(ids.size());
  }

  @Test
  void idsAreUniqueAcrossThreads() {
    var seen = ConcurrentHashMap.<UUID>newKeySet();
    IntStream.range(0, 8).parallel().forEach(t -> {
      for (int i = 0; i < 5_000; i++) {
        seen.add(Ids.newId());
      }
    });
    assertThat(seen).hasSize(40_000);
  }

  @Test
  void moneyRoundsDownToWholeRupees() {
    assertThat(Money.floorToRupee(84_950)).isEqualTo(84_900);
    assertThat(Money.floorToRupee(84_900)).isEqualTo(84_900);
    assertThat(Money.floorToRupee(99)).isZero();
    assertThat(Money.rupees(999)).isEqualTo(99_900);
    assertThatThrownBy(() -> Money.floorToRupee(-1)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void pagesStartAt1AndUseOffsets() {
    PageQuery q = PageQuery.of(3, PageQuery.ADMIN_SIZE);
    assertThat(q.offset()).isEqualTo(100);
    assertThat(PageQuery.of(null, PageQuery.PERSONAL_SIZE)).isEqualTo(new PageQuery(1, 20));
    assertThat(PageQuery.of(null, null, PageQuery.PUBLIC_SIZE, PageQuery.PUBLIC_MAX).size()).isEqualTo(24);
    assertThatThrownBy(() -> PageQuery.of(1, 49, PageQuery.PUBLIC_SIZE, PageQuery.PUBLIC_MAX))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.BAD_REQUEST));
    assertThatThrownBy(() -> PageQuery.of(0, 20)).isInstanceOf(ApiException.class);
  }

  @Test
  void pageCountsTotalPages() {
    PageQuery q = new PageQuery(2, 20);
    assertThat(Page.of(List.of("a"), q, 41)).isEqualTo(new Page<>(List.of("a"), 2, 20, 41, 3));
    assertThat(Page.of(List.of(), new PageQuery(1, 20), 0).totalPages()).isEqualTo(1);
    assertThat(Page.of(List.of(1, 2), q, 22).map(String::valueOf).items()).containsExactly("1", "2");
  }

  @Test
  void idempotencyKeyMustBeAUuid() {
    UUID key = UUID.randomUUID();
    assertThat(IdempotencyKey.parse(key.toString())).isEqualTo(key);
    for (String bad : new String[] {null, "", "abc", "1-1-1-1-1"}) {
      assertThatThrownBy(() -> IdempotencyKey.parse(bad))
          .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.BAD_REQUEST));
    }
  }

  @Test
  void repeatedKeyNeedsTheSameData() {
    record StockEntry(UUID variant, String type, int quantity) {}
    UUID variant = UUID.randomUUID();
    IdempotencyKey.requireSameRequest(new StockEntry(variant, "RECEIVED", 5), new StockEntry(variant, "RECEIVED", 5));
    assertThatThrownBy(() -> IdempotencyKey.requireSameRequest(
            new StockEntry(variant, "RECEIVED", 5), new StockEntry(variant, "RECEIVED", 6)))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.KEY_REUSED));
  }

  @Test
  void everyErrorCodeOfTheDesignExists() {
    // LLD section 2, table of status codes.
    assertThat(ErrorCode.VALIDATION_FAILED.status().value()).isEqualTo(422);
    assertThat(ErrorCode.TRY_AGAIN.status().value()).isEqualTo(503);
    assertThat(ErrorCode.RECENT_LOGIN_REQUIRED.status().value()).isEqualTo(403);
    assertThat(ErrorCode.values()).hasSize(29);
  }
}

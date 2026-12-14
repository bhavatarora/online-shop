package com.shop.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Price, search text and search words (no database). */
class ProductRulesTest {

  @Test
  void priceRoundsDownToAWholeRupee() {
    assertThat(Price.of(99_900, 15)).isEqualTo(84_900); // ₹999 at 15% is ₹849
    assertThat(Price.of(129_900, 10)).isEqualTo(116_900);
    assertThat(Price.of(49_950, 0)).isEqualTo(49_950); // no discount: the MRP, paise and all
    assertThat(Price.of(49_950, 1)).isEqualTo(49_400);
    assertThat(Price.of(100, 90)).isZero();
  }

  @Test
  void searchTextIsNormalised() {
    assertThat(SearchText.normalise("Men's Cotton-Shirt (Sky Blue)!")).isEqualTo("mens cotton shirt sky blue");
    assertThat(SearchText.normalise("कुर्ता  पुरुषों के लिए")).isEqualTo("कुर्ता पुरुषों के लिए");
    assertThat(SearchText.forProduct("Classic shirt", "clothes, men", List.of("White", "Sky blue")))
        .isEqualTo(" classic shirt clothes men white sky blue");
  }

  @Test
  void searchWordsFollowTheRules() {
    assertThat(SearchQuery.patterns("shirt")).containsExactly("%shirt%");
    assertThat(SearchQuery.patterns("Shirts for Men")).containsExactly("%shirt%", "% men%");
    assertThat(SearchQuery.patterns("a bag of the best")).containsExactly("%bag%", "%best%");
    assertThat(SearchQuery.patterns("XL tee")).containsExactly("% xl%", "%tee%");
    assertThat(SearchQuery.patterns("100% cotton_shirt")).containsExactly("%100%", "%cotton%", "%shirt%");
    assertThat(SearchQuery.patterns("one two three four five six seven")).hasSize(6);
    assertThat(SearchQuery.patterns("  ")).isEmpty();
  }
}

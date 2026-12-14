package com.shop.catalogue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The admin search on {@code catalogue.product p}: the customers' word search, or a SKU containing the typed text.
 *
 * @param condition SQL for a where clause
 */
public record AdminSearch(String condition, Map<String, Object> params) {

  /** @param skuCondition SQL with {@code lower(v.sku) like :sku escape '\'} in it */
  public static AdminSearch of(String typed, String skuCondition) {
    String text = typed == null ? "" : typed.trim();
    if (text.isEmpty()) {
      return new AdminSearch("true", Map.of());
    }
    Map<String, Object> params = new HashMap<>();
    List<String> words = new ArrayList<>();
    List<String> patterns = SearchQuery.patterns(text);
    for (int i = 0; i < patterns.size(); i++) {
      words.add("p.search_text like :w" + i);
      params.put("w" + i, patterns.get(i));
    }
    params.put("sku", "%" + text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
    return new AdminSearch(
        "(" + (words.isEmpty() ? "false" : String.join(" and ", words)) + " or " + skuCondition + ")", params);
  }
}

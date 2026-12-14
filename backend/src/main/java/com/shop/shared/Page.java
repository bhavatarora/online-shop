package com.shop.shared;

import java.util.List;
import java.util.function.Function;

/** A page of a list: {@code { items, page, size, totalItems, totalPages }}, pages starting at 1. */
public record Page<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

  public static <T> Page<T> of(List<T> items, PageQuery query, long totalItems) {
    int totalPages = (int) Math.max(1, (totalItems + query.size() - 1) / query.size());
    return new Page<>(List.copyOf(items), query.page(), query.size(), totalItems, totalPages);
  }

  public <R> Page<R> map(Function<T, R> mapper) {
    return new Page<>(items.stream().map(mapper).toList(), page, size, totalItems, totalPages);
  }
}

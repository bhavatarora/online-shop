package com.shop.shared;

/**
 * LLD section 2: every paged list uses page numbers starting at 1 ({@code LIMIT} and {@code OFFSET}), with the ID
 * as the last sort column so the order is stable.
 */
public record PageQuery(int page, int size) {

  /** Public lists: 24 by default, at most 48. */
  public static final int PUBLIC_SIZE = 24;
  public static final int PUBLIC_MAX = 48;
  /** Admin lists. */
  public static final int ADMIN_SIZE = 50;
  /** My orders and notifications. */
  public static final int PERSONAL_SIZE = 20;

  public PageQuery {
    if (page < 1) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "The page starts at 1");
    }
    if (size < 1) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "The page size must be at least 1");
    }
  }

  /** A list with a fixed page size. */
  public static PageQuery of(Integer page, int size) {
    return new PageQuery(page == null ? 1 : page, size);
  }

  /** A list where the caller may choose the size up to a maximum. */
  public static PageQuery of(Integer page, Integer size, int defaultSize, int maxSize) {
    int chosen = size == null ? defaultSize : size;
    if (chosen > maxSize) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "The page size can be at most " + maxSize);
    }
    return new PageQuery(page == null ? 1 : page, chosen);
  }

  public long offset() {
    return (long) (page - 1) * size;
  }
}

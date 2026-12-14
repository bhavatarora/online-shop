package com.shop.shared;

/** The ID is always the last sort column, so the order is stable between pages. */
public record PageQuery(int page, int size) {

  public static final int PUBLIC_SIZE = 24;
  public static final int PUBLIC_MAX = 48;
  public static final int ADMIN_SIZE = 50;
  public static final int PERSONAL_SIZE = 20;

  public PageQuery {
    if (page < 1) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "The page starts at 1");
    }
    if (size < 1) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "The page size must be at least 1");
    }
  }

  public static PageQuery of(Integer page, int size) {
    return new PageQuery(page == null ? 1 : page, size);
  }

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

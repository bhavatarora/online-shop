package com.shop.catalogue;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface CatalogueApi {

  /** Variants of products of every status, as they are now; unknown IDs are not in the answer. */
  Map<UUID, Item> items(Collection<UUID> variantIds);

  /**
   * @param size null if the product has no sizes; the same for the colour, and for the SKU if none was entered
   * @param photo the first of its colour, then the first for all colours, then the first; null without photos
   * @param sold the product is published and the variant is on sale
   */
  record Item(
      UUID variantId, UUID productId, String slug, String name, String size, String colour, String sku, Photo photo,
      long mrpPaise, long pricePaise, boolean sold) {}
}

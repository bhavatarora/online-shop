package com.shop.cart.domain;

import com.shop.catalogue.Photo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * Always with the current prices and stock; none of it is stored with the cart.
 *
 * @param itemsTotalPaise without items that cannot be bought
 */
public record Cart(List<CartItem> items, long itemsTotalPaise, boolean canCheckout) {

  public enum CartProblem {
    NOT_SOLD,
    OUT_OF_STOCK,
    /** More in the cart than available. */
    NOT_ENOUGH
  }

  /** {@code maxQuantity} is the smaller of 10 and the available number. */
  public record CartItem(
      UUID variantId, String slug, String name,
      @Schema(types = {"string", "null"}) String size,
      @Schema(types = {"string", "null"}) String colour,
      @Schema(types = {"object", "null"}) Photo image,
      long mrpPaise, long pricePaise, int quantity, int maxQuantity,
      @Schema(types = {"string", "null"}) CartProblem problem) {

    boolean canBeBought() {
      return problem == null || problem == CartProblem.NOT_ENOUGH;
    }
  }
}

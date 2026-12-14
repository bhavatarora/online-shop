package com.shop.cart.web;

import com.shop.cart.CartLine;
import com.shop.cart.domain.Cart;
import com.shop.cart.domain.CartService;
import com.shop.shared.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cart")
@Tag(name = "Cart")
class CartController {

  private final CartService cartService;

  CartController(CartService cartService) {
    this.cartService = cartService;
  }

  record QuantityForm(int quantity) {}

  @GetMapping
  @Operation(summary = "The customer's cart with current prices and stock")
  public Cart cart() {
    return cartService.cart(CurrentUser.require().accountId());
  }

  @PutMapping("/items/{variantId}")
  @Operation(summary = "Add an item or set its quantity, 1 to 10; at most 50 different items")
  public Cart setQuantity(@PathVariable UUID variantId, @RequestBody QuantityForm form) {
    return cartService.setQuantity(CurrentUser.require().accountId(), variantId, form.quantity());
  }

  @DeleteMapping("/items/{variantId}")
  @Operation(summary = "Take an item out of the cart")
  public Cart remove(@PathVariable UUID variantId) {
    return cartService.remove(CurrentUser.require().accountId(), variantId);
  }

  @PostMapping("/merge")
  @Operation(summary = "After login: add the items collected as a visitor; the larger quantity counts")
  public Cart merge(@RequestBody List<CartLine> lines) {
    return cartService.merge(CurrentUser.require().accountId(), lines);
  }

  @PostMapping("/preview")
  @Operation(summary = "The cart of a visitor, from the items in their browser; nothing is saved")
  public Cart preview(@RequestBody List<CartLine> lines) {
    return cartService.preview(lines);
  }
}

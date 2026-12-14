package com.shop.inventory.web;

import com.shop.inventory.domain.StockEntryService;
import com.shop.inventory.domain.StockEntryService.EntryType;
import com.shop.inventory.domain.StockEntryService.StockNumbers;
import com.shop.shared.CurrentUser;
import com.shop.shared.IdempotencyKey;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Admin: stock")
class StockEntriesController {

  private final StockEntryService stockEntryService;

  StockEntriesController(StockEntryService stockEntryService) {
    this.stockEntryService = stockEntryService;
  }

  /** {@code expectedOnHand} is the number the admin saw; only for COUNTED. */
  record StockEntryForm(
      EntryType type,
      Integer quantity,
      @Schema(types = {"integer", "null"}) Integer expectedOnHand,
      @Schema(types = {"string", "null"}) String note) {}

  @PostMapping("/api/v1/admin/stock/{variantId}/entries")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Goods received, damaged items or a count; repeating the same key changes the stock once")
  public StockNumbers add(
      @PathVariable UUID variantId, @RequestHeader(IdempotencyKey.HEADER) String key, @RequestBody StockEntryForm form) {
    return stockEntryService.add(variantId, IdempotencyKey.parse(key),
        new StockEntryService.Entry(form.type(), form.quantity(), form.expectedOnHand(), form.note()),
        CurrentUser.require().userId());
  }
}

package com.shop.notification.web;

import com.shop.notification.domain.StockAlerts;
import com.shop.shared.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stock-alerts")
@Tag(name = "Notifications")
class StockAlertsController {

  private final StockAlerts stockAlerts;

  StockAlertsController(StockAlerts stockAlerts) {
    this.stockAlerts = stockAlerts;
  }

  @GetMapping
  @Operation(summary = "The items the customer waits for")
  public List<UUID> mine() {
    return stockAlerts.waitingFor(CurrentUser.require().accountId());
  }

  @PutMapping("/{variantId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Tell me when this sold-out item is back; 409 ITEM_AVAILABLE if it can be bought now")
  public void add(@PathVariable UUID variantId) {
    stockAlerts.add(CurrentUser.require().accountId(), variantId);
  }

  @DeleteMapping("/{variantId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Stop waiting for this item")
  public void cancel(@PathVariable UUID variantId) {
    stockAlerts.cancel(CurrentUser.require().accountId(), variantId);
  }
}

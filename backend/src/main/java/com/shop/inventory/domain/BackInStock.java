package com.shop.inventory.domain;

import com.shop.inventory.VariantBackInStock;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
class BackInStock {

  private final ApplicationEventPublisher applicationEventPublisher;

  BackInStock(ApplicationEventPublisher applicationEventPublisher) {
    this.applicationEventPublisher = applicationEventPublisher;
  }

  void announceIfSo(UUID variantId, int availableBefore, int availableAfter) {
    if (availableBefore <= 0 && availableAfter > 0) {
      applicationEventPublisher.publishEvent(new VariantBackInStock(variantId));
    }
  }
}

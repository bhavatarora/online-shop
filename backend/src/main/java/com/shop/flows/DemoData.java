package com.shop.flows;

import com.shop.catalogue.DemoProducts;
import com.shop.inventory.StockIntake;
import com.shop.shared.ShopProperties;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Fills a local shop with demo products at the start. */
@Component
class DemoData implements ApplicationRunner {

  enum Mode {
    OFF,
    /** Only if there is no product at all. */
    WHEN_EMPTY,
    /** Next to the products that are there; those already added are skipped. */
    ADD
  }

  private static final Logger log = LoggerFactory.getLogger(DemoData.class);

  private final DemoProducts demoProducts;
  private final StockIntake stockIntake;
  private final Mode mode;

  DemoData(
      DemoProducts demoProducts, StockIntake stockIntake, ShopProperties shopProperties,
      @Value("${shop.demo-data:off}") Mode mode) {
    if (mode != Mode.OFF && !shopProperties.isLocal()) {
      throw new IllegalStateException("shop.demo-data is only for shop.environment local");
    }
    this.demoProducts = demoProducts;
    this.stockIntake = stockIntake;
    this.mode = mode;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (mode == Mode.OFF || (mode == Mode.WHEN_EMPTY && !demoProducts.noProductsYet())) {
      return;
    }
    Map<UUID, Integer> stock = demoProducts.create();
    stock.forEach((variantId, quantity) -> {
      if (quantity > 0) {
        stockIntake.receive(variantId, quantity, "Demo data");
      }
    });
    log.info("Demo data: {} new variants", stock.size());
  }
}

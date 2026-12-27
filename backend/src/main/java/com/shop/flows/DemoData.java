package com.shop.flows;

import com.shop.catalogue.DemoProducts;
import com.shop.delivery.DeliveryApi;
import com.shop.inventory.StockIntake;
import com.shop.shared.ShopProperties;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Fills a local shop with demo products and PIN codes at the start. */
@Component
class DemoData implements ApplicationRunner {

  enum Mode {
    OFF,
    /** Only if there is no product at all. */
    WHEN_EMPTY,
    /** Next to the products that are there; those already added are skipped. */
    ADD
  }

  private static final Map<String, String> DEMO_PIN_CODES = Map.of(
      "560001", "Bengaluru, MG Road", "560038", "Bengaluru, Indiranagar", "560102", "Bengaluru, HSR Layout",
      "570001", "Mysuru", "600001", "Chennai, George Town");

  private static final Logger log = LoggerFactory.getLogger(DemoData.class);

  private final DemoProducts demoProducts;
  private final StockIntake stockIntake;
  private final DeliveryApi deliveryApi;
  private final TenantDirectory tenantDirectory;
  private final Mode mode;

  DemoData(
      DemoProducts demoProducts, StockIntake stockIntake, DeliveryApi deliveryApi, ShopProperties shopProperties,
      @Value("${shop.demo-data:off}") Mode mode) {
    this(demoProducts, stockIntake, deliveryApi, null, shopProperties, mode);
  }

  @Autowired
  DemoData(
      DemoProducts demoProducts, StockIntake stockIntake, DeliveryApi deliveryApi, TenantDirectory tenantDirectory,
      ShopProperties shopProperties, @Value("${shop.demo-data:off}") Mode mode) {
    if (mode != Mode.OFF && !shopProperties.isLocal()) {
      throw new IllegalStateException("shop.demo-data is only for shop.environment local");
    }
    this.demoProducts = demoProducts;
    this.stockIntake = stockIntake;
    this.deliveryApi = deliveryApi;
    this.tenantDirectory = tenantDirectory;
    this.mode = mode;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (mode == Mode.OFF) {
      return;
    }
    if (tenantDirectory == null) {
      TenantContext.run(TenantContext.DEFAULT_TENANT, this::seedTenant);
      return;
    }
    for (TenantInfo tenant : tenantDirectory.active()) {
      TenantContext.run(tenant, this::seedTenant);
    }
  }

  private void seedTenant() {
    if (deliveryApi.noServiceAreasYet()) {
      DEMO_PIN_CODES.forEach((pinCode, areaName) -> deliveryApi.addServiceAreas(List.of(pinCode), areaName, null));
    }
    if (mode == Mode.WHEN_EMPTY && !demoProducts.noProductsYet()) {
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

package com.shop.flows;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.shop.ShopTest;
import com.shop.catalogue.DemoProducts;
import com.shop.catalogue.ImageProperties;
import com.shop.delivery.DeliveryApi;
import com.shop.inventory.StockIntake;
import com.shop.shared.ShopProperties;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.util.FileSystemUtils;

@ShopTest
class DemoDataTest {

  @Autowired DemoProducts demoProducts;
  @Autowired StockIntake stockIntake;
  @Autowired DeliveryApi deliveryApi;
  @Autowired ShopProperties shopProperties;
  @Autowired ImageProperties imageProperties;
  @Autowired JdbcClient jdbcClient;

  @AfterEach
  void cleanUp() throws Exception {
    jdbcClient.sql("delete from delivery.service_area").update();
    jdbcClient.sql("delete from settings.setting_change").update();
    jdbcClient.sql("delete from inventory.stock_movement").update();
    jdbcClient.sql("delete from inventory.stock_level").update();
    jdbcClient.sql("delete from catalogue.product_image").update();
    jdbcClient.sql("delete from catalogue.product_variant").update();
    jdbcClient.sql("delete from catalogue.product_option").update();
    jdbcClient.sql("delete from catalogue.product").update();
    FileSystemUtils.deleteRecursively(imageProperties.folder());
  }

  private void start(DemoData.Mode mode) {
    new DemoData(demoProducts, stockIntake, deliveryApi, shopProperties, mode).run(null);
  }

  private long count(String sql) {
    return jdbcClient.sql("select count(*) from " + sql).query(Long.class).single();
  }

  @Test
  void fillsAnEmptyShopOnceWithTwelvePublishedProducts() {
    start(DemoData.Mode.OFF);
    assertThat(count("catalogue.product")).isZero();

    start(DemoData.Mode.WHEN_EMPTY);
    start(DemoData.Mode.WHEN_EMPTY);
    start(DemoData.Mode.ADD);
    assertThat(count("catalogue.product where status = 'PUBLISHED'")).isEqualTo(12);
    assertThat(count("catalogue.product")).isEqualTo(12);
    assertThat(count("catalogue.product p where not exists (select 1 from catalogue.product_image i where i.product_id = p.id)"))
        .isZero();
    assertThat(count("catalogue.product_variant v left join inventory.stock_level s on s.variant_id = v.id"
        + " where coalesce(s.on_hand, 0) = 0")).as("sold out").isEqualTo(5);
    assertThat(count("inventory.stock_level s where s.on_hand <> (select sum(m.change) from inventory.stock_movement m"
        + " where m.variant_id = s.variant_id)")).isZero();
  }

  @Test
  void ownProductsStayAndGetDemoProductsOnlyWhenAskedFor() {
    jdbcClient.sql("""
            insert into catalogue.product (id, name, slug, description, keywords, search_text, mrp_paise, discount_percent,
              price_paise, status, updated_by)
            values (gen_random_uuid(), 'Test', 'test', 'x', '', ' test', 9000, 0, 9000, 'DRAFT', gen_random_uuid())""").update();
    start(DemoData.Mode.WHEN_EMPTY);
    assertThat(count("catalogue.product")).isEqualTo(1);
    assertThat(count("delivery.service_area where active")).as("PIN codes, as there were none").isEqualTo(5);
    start(DemoData.Mode.ADD);
    assertThat(count("catalogue.product")).isEqualTo(13);
    assertThat(jdbcClient.sql("select name || status from catalogue.product where slug = 'test'").query(String.class).list())
        .isEqualTo(List.of("TestDRAFT"));
  }

  @Test
  void isRefusedInProduction() {
    ShopProperties production = mock(ShopProperties.class);
    when(production.isLocal()).thenReturn(false);
    assertThatThrownBy(() -> new DemoData(demoProducts, stockIntake, deliveryApi, production, DemoData.Mode.WHEN_EMPTY))
        .hasMessageContaining("only for shop.environment local");
    new DemoData(demoProducts, stockIntake, deliveryApi, production, DemoData.Mode.OFF); // fine
  }
}

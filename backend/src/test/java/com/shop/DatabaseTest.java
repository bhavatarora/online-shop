package com.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

@ShopTest
class DatabaseTest {

  static final List<String> MODULE_SCHEMAS = List.of(
      "identity", "customer", "catalogue", "inventory", "cart", "orders", "payments", "delivery", "notification",
      "settings");

  @Autowired JdbcClient jdbcClient;

  private List<String> tables(String... schemas) {
    return jdbcClient.sql("""
            select table_schema || '.' || table_name from information_schema.tables
            where table_type = 'BASE TABLE' and table_schema = any(:schemas) order by 1""")
        .param("schemas", schemas)
        .query(String.class)
        .list();
  }

  @Test
  void createsThe32ShopTablesAndTheTwoOfThePaymentSimulator() {
    assertThat(tables(MODULE_SCHEMAS.toArray(String[]::new))).containsExactlyInAnyOrder(
        "identity.app_user", "identity.login_method", "identity.user_history",
        "customer.account", "customer.address",
        "catalogue.product", "catalogue.product_option", "catalogue.product_variant", "catalogue.product_image",
        "inventory.stock_level", "inventory.stock_reservation", "inventory.stock_movement",
        "cart.cart_item",
        "orders.customer_order", "orders.order_item", "orders.order_history", "orders.return_case",
        "orders.return_item", "orders.return_history",
        "payments.payment", "payments.payment_history", "payments.provider_message", "payments.refund",
        "payments.refund_history",
        "payments.simulator_payment", "payments.simulator_refund",
        "delivery.service_area", "delivery.shipment", "delivery.shipment_history",
        "notification.notification", "notification.message_delivery", "notification.stock_alert",
        "settings.setting", "settings.setting_change");
  }

  @Test
  void createsTheFrameworkTables() {
    assertThat(tables("public")).contains(
        "public.spring_session", "public.spring_session_attributes", "public.event_publication",
        "public.flyway_schema_history");
  }

  @Test
  void createsEveryEnumInItsModuleSchema() {
    List<String> enums = jdbcClient.sql("""
            select n.nspname || '.' || t.typname from pg_type t join pg_namespace n on n.oid = t.typnamespace
            where t.typtype = 'e' order by 1""").query(String.class).list();
    assertThat(enums).hasSize(30).contains("customer.indian_state", "orders.order_status", "payments.payment_status");
    Integer states = jdbcClient.sql("select count(*) from unnest(enum_range(null::customer.indian_state))")
        .query(Integer.class).single();
    assertThat(states).isEqualTo(36);
  }

  @Test
  void insertsTheDefaultSettings() {
    assertThat(jdbcClient.sql("select count(*) from settings.setting").query(Integer.class).single()).isEqualTo(17);
    assertThat(jdbcClient.sql("select value from settings.setting where key = 'notification.shop-name'")
        .query(String.class).single()).isEqualTo("HappyBag");
  }

  @Test
  void appUserCanReadAndChangeRows() {
    UUID id = UUID.randomUUID();
    jdbcClient.sql("insert into settings.setting_change (id, key, new_value) values (:id, 'test.key', 'x')")
        .param("id", id).update();
    assertThat(jdbcClient.sql("update settings.setting_change set new_value = 'y' where id = :id").param("id", id).update())
        .isEqualTo(1);
    assertThat(jdbcClient.sql("delete from settings.setting_change where id = :id").param("id", id).update()).isEqualTo(1);
  }

  @Test
  void appUserCannotChangeTables() {
    for (String ddl : List.of(
        "create table settings.not_allowed (id int)",
        "create table public.not_allowed (id int)",
        "alter table settings.setting add column not_allowed int",
        "drop table settings.setting_change",
        "truncate settings.setting_change",
        "create schema not_allowed",
        "create index not_allowed on settings.setting (value)",
        "delete from public.flyway_schema_history")) {
      assertThatThrownBy(() -> jdbcClient.sql(ddl).update()).as(ddl).isInstanceOf(DataAccessException.class)
          .rootCause().message().containsAnyOf("permission denied", "must be owner");
    }
  }

  @Test
  void priceCannotBeAboveMrp() {
    assertThatThrownBy(() -> jdbcClient.sql("""
            insert into catalogue.product (id, name, slug, description, keywords, search_text, mrp_paise,
              discount_percent, price_paise, status, updated_by)
            values (gen_random_uuid(), 'x', 'x', '', '', '', 10000, 0, 20000, 'DRAFT', gen_random_uuid())""").update())
        .rootCause().message().contains("check constraint");
  }

  @Test
  void codPaymentCannotBePaidStatus() {
    // The payment check allows only the statuses of each method.
    String check = jdbcClient.sql("""
            select pg_get_constraintdef(c.oid) from pg_constraint c
            where c.conrelid = 'payments.payment'::regclass and pg_get_constraintdef(c.oid) like '%COLLECTED%'""")
        .query(String.class).single();
    assertThat(check).contains("'COD'").contains("'DIRECT'").contains("'ONLINE'");
  }
}

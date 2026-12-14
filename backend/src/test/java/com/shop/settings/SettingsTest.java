package com.shop.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.shop.ShopTest;
import com.shop.shared.ApiError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.PageQuery;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Settings are defined in code with type, default and limits; every change adds setting_change. */
@ShopTest
class SettingsTest {

  @Autowired SettingsApi settingsApi;
  @Autowired List<SettingDefinitions> settingDefinitions;
  @Autowired JdbcClient jdbcClient;

  final UUID admin = UUID.randomUUID();

  @AfterEach
  void restoreDefaults() {
    Map<String, String> defaults = settingDefinitions.stream().flatMap(m -> m.definitions().stream())
        .collect(Collectors.toMap(SettingDefinition::key, SettingDefinition::defaultValue));
    settingsApi.update(defaults, null);
    jdbcClient.sql("delete from settings.setting_change").update();
  }

  @Test
  void flywayDefaultsMatchTheDefinitionsInCode() {
    Map<String, String> inCode = settingDefinitions.stream().flatMap(m -> m.definitions().stream())
        .collect(Collectors.toMap(SettingDefinition::key, SettingDefinition::defaultValue));
    Map<String, String> inDatabase = jdbcClient.sql("select key, value from settings.setting")
        .query((rs, i) -> Map.entry(rs.getString(1), rs.getString(2))).list().stream()
        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    assertThat(inDatabase).isEqualTo(inCode).hasSize(17);
  }

  @Test
  void readsTypedValues() {
    assertThat(settingsApi.bool("orders.returns-accepted")).isTrue();
    assertThat(settingsApi.number("delivery.charge-paise")).isEqualTo(2000);
    assertThat(settingsApi.text("notification.shop-name")).isEqualTo("HappyBag");
    assertThat(settingsApi.list("orders.return-reasons")).containsExactly("DEFECTIVE", "DAMAGED", "WRONG_ITEM");
    assertThatThrownBy(() -> settingsApi.number("orders.returns-accepted")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> settingsApi.text("no.such.key")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void listsEverySettingWithItsLimits() {
    List<SettingsApi.Setting> all = settingsApi.all();
    assertThat(all).hasSize(17);
    assertThat(all).filteredOn(s -> s.key().equals("orders.return-days")).singleElement()
        .satisfies(s -> {
          assertThat(s.type()).isEqualTo(SettingType.NUMBER);
          assertThat(s.min()).isEqualTo(1);
          assertThat(s.max()).isEqualTo(60);
        });
  }

  @Test
  void changesOnlyTheGivenKeysAndRecordsEachChange() {
    Map<String, String> changes = new LinkedHashMap<>();
    changes.put("delivery.charge-paise", "4900");
    changes.put("orders.return-reasons", "WRONG_ITEM, DEFECTIVE");
    changes.put("notification.shop-name", "HappyBag"); // unchanged: no history row
    settingsApi.update(changes, admin);

    assertThat(settingsApi.number("delivery.charge-paise")).isEqualTo(4900);
    assertThat(settingsApi.list("orders.return-reasons")).containsExactly("DEFECTIVE", "WRONG_ITEM");
    var history = settingsApi.changes(PageQuery.of(1, PageQuery.ADMIN_SIZE));
    assertThat(history.totalItems()).isEqualTo(2);
    assertThat(history.items()).extracting(SettingsApi.Change::key)
        .containsExactlyInAnyOrder("delivery.charge-paise", "orders.return-reasons");
    assertThat(history.items()).filteredOn(c -> c.key().equals("delivery.charge-paise")).singleElement()
        .satisfies(c -> {
          assertThat(c.oldValue()).isEqualTo("2000");
          assertThat(c.newValue()).isEqualTo("4900");
          assertThat(c.actorId()).isEqualTo(admin);
        });
  }

  @Test
  void refusesInvalidValuesAndChangesNothing() {
    Map<String, String> changes = Map.of(
        "delivery.charge-paise", "100001",
        "orders.return-days", "seven",
        "orders.return-reasons", "",
        "notification.shop-name", "   ",
        "orders.returns-accepted", "yes",
        "no.such.key", "1",
        "payments.cod-max-paise", "1000");
    assertThatThrownBy(() -> settingsApi.update(changes, admin))
        .isInstanceOfSatisfying(ApiException.class, e -> {
          assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
          assertThat(e.fieldErrors()).extracting(ApiError.FieldError::field).containsExactlyInAnyOrder(
              "delivery.charge-paise", "orders.return-days", "orders.return-reasons", "notification.shop-name",
              "orders.returns-accepted", "no.such.key");
        });
    assertThat(settingsApi.number("payments.cod-max-paise")).isEqualTo(500000);
    assertThat(settingsApi.changes(PageQuery.of(1, 50)).totalItems()).isZero();
  }

  @Test
  void textKeepsItsLimit() {
    assertThatThrownBy(() -> settingsApi.update(Map.of("orders.return-policy-text", "x".repeat(5001)), admin))
        .isInstanceOf(ApiException.class);
    settingsApi.update(Map.of("orders.return-policy-text", "  " + "x".repeat(5000) + "  "), admin);
    assertThat(settingsApi.text("orders.return-policy-text")).hasSize(5000);
  }

  @Test
  void recordsPinCodeChangesInTheSameHistory() {
    settingsApi.recordChange("delivery.pin.560038", null, "active", admin);
    assertThat(settingsApi.changes(PageQuery.of(1, 20)).items()).singleElement()
        .satisfies(c -> assertThat(c.key()).isEqualTo("delivery.pin.560038"));
  }

  @Test
  void historyIsNewestFirstInPages() {
    for (int i = 1; i <= 3; i++) {
      settingsApi.update(Map.of("delivery.charge-paise", String.valueOf(1000 + i)), admin);
    }
    var first = settingsApi.changes(new PageQuery(1, 2));
    assertThat(first.totalPages()).isEqualTo(2);
    assertThat(first.items()).extracting(SettingsApi.Change::newValue).containsExactly("1003", "1002");
    assertThat(settingsApi.changes(new PageQuery(2, 2)).items()).extracting(SettingsApi.Change::newValue)
        .containsExactly("1001");
  }
}

package com.shop.settings;

import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Values are read from the database each time; there is no cache. */
public interface SettingsApi {

  boolean bool(String key);

  long number(String key);

  String text(String key);

  List<String> list(String key);

  List<Setting> all();

  /** All or none; every change adds a {@code setting_change} row. */
  List<Setting> update(Map<String, String> values, UUID actorId);

  Page<Change> changes(PageQuery query);

  /** Records a change of something stored elsewhere, such as a PIN code ({@code delivery.pin.<code>}). */
  void recordChange(String key, String oldValue, String newValue, UUID actorId);

  record Setting(
      String key, SettingType type, String value,
      @Schema(types = {"integer", "null"}) Long min,
      @Schema(types = {"integer", "null"}) Long max,
      List<String> allowed) {}

  record Change(Instant at, String key, String oldValue, String newValue, UUID actorId) {}
}

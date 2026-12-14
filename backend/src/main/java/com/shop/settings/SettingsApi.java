package com.shop.settings;

import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The settings module (LLD section 7). Any module may use it. Values are read from the database each time; there is
 * no cache in the beta.
 */
public interface SettingsApi {

  boolean bool(String key);

  long number(String key);

  String text(String key);

  List<String> list(String key);

  /** Every defined key with its current value, in key order. */
  List<Setting> all();

  /**
   * Changes only the given keys, all or none. Every change adds a {@code setting_change} row. An unknown key or an
   * invalid value is 422 VALIDATION_FAILED with one field error per key.
   */
  List<Setting> update(Map<String, String> values, UUID actorId);

  /** Change history, newest first. */
  Page<Change> changes(PageQuery query);

  /** Records a change of something stored elsewhere, such as a PIN code ({@code delivery.pin.<code>}). */
  void recordChange(String key, String oldValue, String newValue, UUID actorId);

  record Setting(String key, SettingType type, String value, Long min, Long max, List<String> allowed) {}

  record Change(Instant at, String key, String oldValue, String newValue, UUID actorId) {}
}

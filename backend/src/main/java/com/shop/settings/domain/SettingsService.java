package com.shop.settings.domain;

import com.shop.settings.SettingDefinition;
import com.shop.settings.SettingDefinitions;
import com.shop.settings.SettingType;
import com.shop.settings.SettingsApi;
import com.shop.settings.data.SettingChangeEntity;
import com.shop.settings.data.SettingChangeRepository;
import com.shop.settings.data.SettingEntity;
import com.shop.settings.data.SettingRepository;
import com.shop.shared.ApiError;
import com.shop.shared.ApiException;
import com.shop.shared.Ids;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class SettingsService implements SettingsApi {

  private final Map<String, SettingDefinition> definitions;
  private final SettingRepository settingRepository;
  private final SettingChangeRepository settingChangeRepository;
  private final Clock clock;

  SettingsService(List<SettingDefinitions> settingDefinitions, SettingRepository settingRepository, SettingChangeRepository settingChangeRepository) {
    this.definitions = new TreeMap<>();
    for (SettingDefinitions module : settingDefinitions) {
      for (SettingDefinition d : module.definitions()) {
        if (definitions.put(d.key(), d) != null) {
          throw new IllegalStateException("Setting defined twice: " + d.key());
        }
        List<String> problems = new ArrayList<>();
        if (!Objects.equals(d.normalise(d.defaultValue(), problems), d.defaultValue())) {
          throw new IllegalStateException("Default of " + d.key() + " is not valid: " + problems);
        }
      }
    }
    this.settingRepository = settingRepository;
    this.settingChangeRepository = settingChangeRepository;
    this.clock = Clock.systemUTC();
  }

  private SettingDefinition definition(String key, SettingType type) {
    SettingDefinition d = definitions.get(key);
    if (d == null) {
      throw new IllegalArgumentException("Unknown setting: " + key);
    }
    if (d.type() != type) {
      throw new IllegalArgumentException(key + " is " + d.type() + ", not " + type);
    }
    return d;
  }

  /** The stored value, or the code default if the row is missing. */
  private String value(SettingDefinition d) {
    return settingRepository.findById(d.key()).map(SettingEntity::value).orElse(d.defaultValue());
  }

  @Override
  @Transactional(readOnly = true)
  public boolean bool(String key) {
    return Boolean.parseBoolean(value(definition(key, SettingType.BOOLEAN)));
  }

  @Override
  @Transactional(readOnly = true)
  public long number(String key) {
    return Long.parseLong(value(definition(key, SettingType.NUMBER)));
  }

  @Override
  @Transactional(readOnly = true)
  public String text(String key) {
    return value(definition(key, SettingType.TEXT));
  }

  @Override
  @Transactional(readOnly = true)
  public List<String> list(String key) {
    return SettingDefinition.split(value(definition(key, SettingType.LIST)));
  }

  @Override
  @Transactional(readOnly = true)
  public List<Setting> all() {
    Map<String, String> stored = settingRepository.findAll().stream()
        .collect(Collectors.toMap(SettingEntity::key, SettingEntity::value));
    return definitions.values().stream()
        .map(d -> toSetting(d, stored.getOrDefault(d.key(), d.defaultValue())))
        .toList();
  }

  private static Setting toSetting(SettingDefinition d, String value) {
    return new Setting(d.key(), d.type(), value, d.min(), d.max(), d.allowed());
  }

  @Override
  @Transactional
  public List<Setting> update(Map<String, String> values, UUID actorId) {
    Map<String, String> clean = new TreeMap<>();
    List<ApiError.FieldError> errors = new ArrayList<>();
    values.forEach((key, value) -> {
      SettingDefinition d = definitions.get(key);
      if (d == null) {
        errors.add(new ApiError.FieldError(key, "Unknown setting"));
        return;
      }
      List<String> problems = new ArrayList<>();
      String normalised = d.normalise(value, problems);
      if (normalised == null) {
        errors.add(new ApiError.FieldError(key, String.join("; ", problems)));
      } else {
        clean.put(key, normalised);
      }
    });
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }

    Instant now = clock.instant();
    Map<String, SettingEntity> locked = settingRepository.lockAll(clean.keySet()).stream()
        .collect(Collectors.toMap(SettingEntity::key, Function.identity()));
    clean.forEach((key, newValue) -> {
      SettingEntity row = locked.get(key);
      String oldValue = row == null ? definitions.get(key).defaultValue() : row.value();
      if (oldValue.equals(newValue)) {
        return;
      }
      if (row == null) {
        settingRepository.save(new SettingEntity(key, newValue, actorId, now));
      } else {
        row.change(newValue, actorId, now);
      }
      settingChangeRepository.save(new SettingChangeEntity(Ids.newId(), key, oldValue, newValue, actorId, now));
    });
    return all();
  }

  @Override
  @Transactional(readOnly = true)
  public Page<Change> changes(PageQuery query) {
    List<Change> items = settingChangeRepository.page(query.size(), query.offset()).stream()
        .map(c -> new Change(c.createdAt(), c.key(), c.oldValue(), c.newValue(), c.actorId()))
        .toList();
    return Page.of(items, query, settingChangeRepository.count());
  }

  @Override
  @Transactional
  public void recordChange(String key, String oldValue, String newValue, UUID actorId) {
    settingChangeRepository.save(new SettingChangeEntity(Ids.newId(), key, oldValue, newValue, actorId, clock.instant()));
  }
}

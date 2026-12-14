package com.shop.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * One setting key, defined in code by the module that owns it (LLD section 7): its type, default and limits.
 * Flyway inserts the defaults; {@code SettingsDefaultsTest} checks that both agree.
 *
 * @param min      NUMBER: lowest value; TEXT: shortest length (1 = required); LIST: fewest values
 * @param max      NUMBER: highest value; TEXT: longest length
 * @param allowed  LIST: the values that may be chosen
 */
public record SettingDefinition(String key, SettingType type, String defaultValue, Long min, Long max, List<String> allowed) {

  public SettingDefinition {
    Objects.requireNonNull(key);
    Objects.requireNonNull(type);
    allowed = allowed == null ? List.of() : List.copyOf(allowed);
    if (key.length() > 60) {
      throw new IllegalArgumentException("Setting key longer than 60 characters: " + key);
    }
  }

  public static SettingDefinition bool(String key, boolean defaultValue) {
    return new SettingDefinition(key, SettingType.BOOLEAN, String.valueOf(defaultValue), null, null, null);
  }

  public static SettingDefinition number(String key, long defaultValue, long min, long max) {
    return new SettingDefinition(key, SettingType.NUMBER, String.valueOf(defaultValue), min, max, null);
  }

  /** Required text of at most {@code maxLength} characters. */
  public static SettingDefinition text(String key, String defaultValue, int maxLength) {
    return new SettingDefinition(key, SettingType.TEXT, defaultValue, 1L, (long) maxLength, null);
  }

  /** At least one of the allowed values; the default is all of them. */
  public static SettingDefinition list(String key, List<String> allowed) {
    return new SettingDefinition(key, SettingType.LIST, String.join(",", allowed), 1L, null, allowed);
  }

  /**
   * Checks a new value and returns it in its stored form (trimmed; numbers without leading zeros; lists in the
   * order of {@code allowed}, without repeats). Returns null and fills {@code problems} if it is not valid.
   */
  public String normalise(String value, List<String> problems) {
    String v = value == null ? "" : value.trim();
    switch (type) {
      case BOOLEAN -> {
        if (v.equals("true") || v.equals("false")) {
          return v;
        }
        problems.add("Must be true or false");
      }
      case NUMBER -> {
        try {
          long n = Long.parseLong(v);
          if (n < min || n > max) {
            problems.add("Must be from " + min + " to " + max);
          } else {
            return String.valueOf(n);
          }
        } catch (NumberFormatException e) {
          problems.add("Must be a whole number");
        }
      }
      case TEXT -> {
        if (v.length() < min) {
          problems.add("Required");
        } else if (v.length() > max) {
          problems.add("At most " + max + " characters");
        } else {
          return v;
        }
      }
      case LIST -> {
        Set<String> chosen = new LinkedHashSet<>();
        List<String> unknown = new ArrayList<>();
        for (String part : v.isEmpty() ? new String[0] : v.split(",")) {
          String p = part.trim();
          if (allowed.contains(p)) {
            chosen.add(p);
          } else if (!p.isEmpty()) {
            unknown.add(p);
          }
        }
        if (!unknown.isEmpty()) {
          problems.add("Not allowed: " + String.join(", ", unknown) + "; choose from " + String.join(", ", allowed));
        } else if (chosen.size() < min) {
          problems.add("Choose at least " + min);
        } else {
          return String.join(",", allowed.stream().filter(chosen::contains).toList());
        }
      }
    }
    return null;
  }

  /** The values of a LIST setting. */
  public static List<String> split(String value) {
    return value.isBlank() ? List.of() : Arrays.stream(value.split(",")).map(String::trim).toList();
  }
}

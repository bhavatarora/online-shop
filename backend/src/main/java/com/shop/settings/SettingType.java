package com.shop.settings;

/** LLD section 8, admin settings: the kinds of setting values. */
public enum SettingType {
  BOOLEAN,
  NUMBER,
  TEXT,
  /** Comma-separated values from a fixed set, such as the return reasons. */
  LIST
}

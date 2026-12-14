package com.shop.identity.web;

/**
 * LLD section 6: {@code returnTo} must be a path on our own site. Anything that a browser could read as another site
 * (a full address, {@code //host}, a backslash, control characters) is refused.
 */
final class ReturnTo {

  static final int MAX_LENGTH = 500;

  private ReturnTo() {}

  /** The safe path, "/" when none is given, or null if the value is not allowed. */
  static String check(String value) {
    if (value == null || value.isBlank()) {
      return "/";
    }
    if (value.length() > MAX_LENGTH || !value.startsWith("/") || value.startsWith("//")) {
      return null;
    }
    for (char c : value.toCharArray()) {
      if (c == '\\' || c < 0x20 || c == 0x7f) {
        return null;
      }
    }
    return value;
  }
}

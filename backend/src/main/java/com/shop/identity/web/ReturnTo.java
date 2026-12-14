package com.shop.identity.web;

/**
 * {@code returnTo} must be a path on our own site. Anything that a browser could read as another site
 * (a full address, {@code //host}, a backslash, control characters) is refused.
 */
final class ReturnTo {

  static final int MAX_LENGTH = 500;

  private ReturnTo() {}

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

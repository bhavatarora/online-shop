package com.shop.shared;

import java.util.Optional;
import java.util.regex.Pattern;

public final class IndianFormats {

  private static final Pattern MOBILE = Pattern.compile("[6-9]\\d{9}");
  private static final Pattern PIN_CODE = Pattern.compile("[1-9]\\d{5}");

  private IndianFormats() {}

  public static Optional<String> mobile(String text) {
    if (text == null) {
      return Optional.empty();
    }
    String digits = text.replaceAll("[\\s-]", "");
    if (digits.startsWith("+91")) {
      digits = digits.substring(3);
    } else if (digits.startsWith("0091")) {
      digits = digits.substring(4);
    } else if (digits.length() == 12 && digits.startsWith("91")) {
      digits = digits.substring(2);
    } else if (digits.length() == 11 && digits.startsWith("0")) {
      digits = digits.substring(1);
    }
    return MOBILE.matcher(digits).matches() ? Optional.of("+91" + digits) : Optional.empty();
  }

  public static boolean isPinCode(String text) {
    return text != null && PIN_CODE.matcher(text).matches();
  }
}

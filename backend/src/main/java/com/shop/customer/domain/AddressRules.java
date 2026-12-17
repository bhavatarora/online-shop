package com.shop.customer.domain;

import com.shop.customer.CustomerApi.DeliveryAddress;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.IndianFormats;
import java.util.ArrayList;
import java.util.List;

/** One set of rules for every address: the customer's own, and one an admin types for an order. */
final class AddressRules {

  private AddressRules() {}

  /**
   * The address trimmed, with the phone as +91 and 10 digits; otherwise every mistake at once.
   *
   * @param prefix put before each field name, such as {@code "address."}, or empty
   */
  static DeliveryAddress check(DeliveryAddress in, String prefix) {
    List<FieldError> errors = new ArrayList<>();
    String name = required(in.recipientName(), prefix + "recipientName", 100,
        "Enter the name of the person receiving the parcel", errors);
    String phone = IndianFormats.mobile(in.phone()).orElse(null);
    if (phone == null) {
      errors.add(new FieldError(prefix + "phone", "Enter a 10-digit Indian mobile number"));
    }
    String line1 = required(in.line1(), prefix + "line1", 150, "Enter the house number and street", errors);
    String line2 = optional(in.line2(), prefix + "line2", 150, errors);
    String landmark = optional(in.landmark(), prefix + "landmark", 100, errors);
    String city = required(in.city(), prefix + "city", 80, "Enter the city or town", errors);
    if (in.state() == null) {
      errors.add(new FieldError(prefix + "state", "Choose the state"));
    }
    String pin = text(in.pinCode());
    if (!IndianFormats.isPinCode(pin)) {
      errors.add(new FieldError(prefix + "pinCode", "Enter a 6-digit PIN code that does not start with 0"));
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    return new DeliveryAddress(name, phone, line1, line2, landmark, city, in.state(), pin);
  }

  static String text(String value) {
    if (value == null) {
      return null;
    }
    String t = value.trim();
    return t.isEmpty() ? null : t;
  }

  static String required(String value, String field, int max, String missing, List<FieldError> errors) {
    String t = text(value);
    if (t == null) {
      errors.add(new FieldError(field, missing));
    } else if (t.length() > max) {
      errors.add(new FieldError(field, "At most " + max + " characters"));
    }
    return t;
  }

  static String optional(String value, String field, int max, List<FieldError> errors) {
    String t = text(value);
    if (t != null && t.length() > max) {
      errors.add(new FieldError(field, "At most " + max + " characters"));
    }
    return t;
  }
}

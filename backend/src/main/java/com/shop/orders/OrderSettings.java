package com.shop.orders;

import com.shop.settings.SettingDefinition;
import com.shop.settings.SettingDefinitions;
import java.util.List;
import org.springframework.stereotype.Component;

/** Settings owned by the orders module (LLD section 7). */
@Component
public class OrderSettings implements SettingDefinitions {

  public static final String RETURNS_ACCEPTED = "orders.returns-accepted";
  public static final String RETURN_DAYS = "orders.return-days";
  public static final String RETURN_REASONS = "orders.return-reasons";
  public static final String RETURN_POLICY_TEXT = "orders.return-policy-text";
  public static final String UNPAID_HOLD_MINUTES = "orders.unpaid-hold-minutes";
  public static final String COD_CONFIRM_HOURS = "orders.cod-confirm-hours";

  static final String DEFAULT_POLICY =
      "We accept returns only for items that arrive defective, damaged or wrong. Please contact us within the return"
          + " period with your order number and photos of the item.";

  @Override
  public List<SettingDefinition> definitions() {
    return List.of(
        SettingDefinition.bool(RETURNS_ACCEPTED, true),
        SettingDefinition.number(RETURN_DAYS, 7, 1, 60),
        SettingDefinition.list(RETURN_REASONS, List.of("DEFECTIVE", "DAMAGED", "WRONG_ITEM")),
        SettingDefinition.text(RETURN_POLICY_TEXT, DEFAULT_POLICY, 5000),
        SettingDefinition.number(UNPAID_HOLD_MINUTES, 15, 5, 60),
        SettingDefinition.number(COD_CONFIRM_HOURS, 48, 1, 168));
  }
}

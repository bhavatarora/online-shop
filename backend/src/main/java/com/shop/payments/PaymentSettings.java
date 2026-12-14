package com.shop.payments;

import com.shop.settings.SettingDefinition;
import com.shop.settings.SettingDefinitions;
import java.util.List;
import org.springframework.stereotype.Component;

/** Settings owned by the payments module (LLD section 7). */
@Component
public class PaymentSettings implements SettingDefinitions {

  public static final String ONLINE_ENABLED = "payments.online-enabled";
  public static final String COD_ENABLED = "payments.cod-enabled";
  public static final String COD_MAX_PAISE = "payments.cod-max-paise";

  @Override
  public List<SettingDefinition> definitions() {
    return List.of(
        SettingDefinition.bool(ONLINE_ENABLED, true),
        SettingDefinition.bool(COD_ENABLED, true),
        SettingDefinition.number(COD_MAX_PAISE, 500_000, 0, 10_000_000));
  }
}

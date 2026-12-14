package com.shop.delivery;

import com.shop.settings.SettingDefinition;
import com.shop.settings.SettingDefinitions;
import java.util.List;
import org.springframework.stereotype.Component;

/** Settings owned by the delivery module (LLD section 7). PIN code changes use the key delivery.pin.&lt;code&gt;. */
@Component
public class DeliverySettings implements SettingDefinitions {

  public static final String CHARGE_PAISE = "delivery.charge-paise";
  public static final String FREE_FROM_PAISE = "delivery.free-from-paise";

  @Override
  public List<SettingDefinition> definitions() {
    return List.of(
        SettingDefinition.number(CHARGE_PAISE, 2_000, 0, 100_000),
        SettingDefinition.number(FREE_FROM_PAISE, 50_000, 0, 10_000_000));
  }
}

package com.shop.settings;

import java.util.List;

/** Implemented by each module that has settings, as a Spring bean, to define its keys (LLD section 7). */
public interface SettingDefinitions {

  List<SettingDefinition> definitions();
}

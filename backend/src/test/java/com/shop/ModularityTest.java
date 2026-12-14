package com.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

/**
 * LLD section 1: module boundaries. Each module uses only the public top package of the modules it may call
 * (declared in its package-info.java); views and flows may use any module, and no module uses them.
 */
class ModularityTest {

  static final ApplicationModules MODULES = ApplicationModules.of(ShopApplication.class);

  @Test
  void modulesKeepTheirBoundaries() {
    MODULES.verify();
  }

  @Test
  void theDesignedModulesExist() {
    assertThat(MODULES.stream().map(ApplicationModule::getIdentifier).map(Object::toString)).containsExactlyInAnyOrder(
        "shared", "settings", "identity", "customer", "catalogue", "inventory", "cart", "orders", "payments",
        "delivery", "notification", "views", "flows");
  }

  @Test
  void noModuleDependsOnViewsOrFlows() {
    for (ApplicationModule module : MODULES) {
      String name = module.getIdentifier().toString();
      if (name.equals("views") || name.equals("flows")) {
        continue;
      }
      var dependencies = module.getDirectDependencies(MODULES);
      assertThat(dependencies.containsModuleNamed("views")).as(name + " uses views").isFalse();
      assertThat(dependencies.containsModuleNamed("flows")).as(name + " uses flows").isFalse();
    }
  }
}

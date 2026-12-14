package com.shop.settings.web;

import com.shop.settings.SettingsApi;
import com.shop.settings.SettingsApi.Setting;
import com.shop.shared.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/settings")
@Tag(name = "Admin: settings")
class AdminSettingsController {

  private final SettingsApi settingsApi;
  private final CurrentUser currentUser;

  AdminSettingsController(SettingsApi settingsApi, CurrentUser currentUser) {
    this.settingsApi = settingsApi;
    this.currentUser = currentUser;
  }

  @GetMapping
  @Operation(summary = "All settings with their type and limits")
  public List<Setting> settings() {
    return settingsApi.all();
  }

  @PutMapping
  @Operation(summary = "Change the given settings, all or none; needs a recent login")
  public List<Setting> change(@RequestBody Map<String, String> values) {
    return settingsApi.update(values, currentUser.requireRecentLogin().userId());
  }
}

package com.shop.tenant;

import com.shop.tenant.TenantAdminService.CreateTenantRequest;
import com.shop.tenant.TenantAdminService.TenantView;
import com.shop.tenant.TenantAdminService.UpdateTenantRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/tenants")
@Tag(name = "Admin: tenants")
class TenantAdminController {

  private final PlatformAdmins platformAdmins;
  private final TenantAdminService tenantAdminService;

  TenantAdminController(PlatformAdmins platformAdmins, TenantAdminService tenantAdminService) {
    this.platformAdmins = platformAdmins;
    this.tenantAdminService = tenantAdminService;
  }

  @GetMapping
  @Operation(summary = "All shops with their domains and administrators; platform administrators only")
  public List<TenantView> tenants() {
    platformAdmins.require(false);
    return tenantAdminService.list();
  }

  @GetMapping("/{id}")
  @Operation(summary = "One shop; platform administrators only")
  public TenantView tenant(@PathVariable UUID id) {
    platformAdmins.require(false);
    return tenantAdminService.get(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create a shop with its domains; platform administrators only, needs a recent login")
  public TenantView create(@RequestBody CreateTenantRequest request) {
    platformAdmins.require(true);
    return tenantAdminService.create(request);
  }

  @PutMapping("/{id}")
  @Operation(summary = "Change a shop's name, address, domains or active state; platform administrators only, needs a recent login")
  public TenantView update(@PathVariable UUID id, @RequestBody UpdateTenantRequest request) {
    platformAdmins.require(true);
    return tenantAdminService.update(id, request);
  }
}

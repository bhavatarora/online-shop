package com.shop.delivery.web;

import com.shop.delivery.domain.ServiceAreaService;
import com.shop.delivery.domain.ServiceAreaService.ServiceArea;
import com.shop.shared.CurrentUser;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/service-areas")
@Tag(name = "Admin: settings")
class ServiceAreasController {

  private final ServiceAreaService serviceAreaService;
  private final CurrentUser currentUser;

  ServiceAreasController(ServiceAreaService serviceAreaService, CurrentUser currentUser) {
    this.serviceAreaService = serviceAreaService;
    this.currentUser = currentUser;
  }

  record AddAreasForm(List<String> pinCodes, @Schema(types = {"string", "null"}) String areaName) {}

  record AreaForm(@Schema(types = {"string", "null"}) String areaName, boolean active) {}

  @GetMapping
  @Operation(summary = "PIN codes the shop delivers to or did before; search by the start of the PIN code or the area name")
  public Page<ServiceArea> areas(@RequestParam(required = false) String q, @RequestParam(required = false) Integer page) {
    return serviceAreaService.page(q, PageQuery.of(page, PageQuery.ADMIN_SIZE));
  }

  @PostMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Add or switch on up to 1,000 PIN codes; needs a recent login")
  public void add(@RequestBody AddAreasForm form) {
    serviceAreaService.add(form.pinCodes(), form.areaName(), currentUser.requireRecentLogin().userId());
  }

  @PutMapping("/{pinCode}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Name a PIN code, switch it on or off; needs a recent login")
  public void change(@PathVariable String pinCode, @RequestBody AreaForm form) {
    serviceAreaService.change(pinCode, form.areaName(), form.active(), currentUser.requireRecentLogin().userId());
  }
}

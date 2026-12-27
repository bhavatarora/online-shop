package com.shop.payments.web;

import com.shop.payments.domain.ProviderMessages;
import com.shop.shared.ApiException;
import com.shop.shared.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Public")
class PaymentWebhookController {

  private final ProviderMessages providerMessages;

  PaymentWebhookController(ProviderMessages providerMessages) {
    this.providerMessages = providerMessages;
  }

  /** The body stays as it came, because the signature is over exactly these bytes. */
  @PostMapping("/api/v1/payments/webhook/{provider}")
  @Operation(summary = "Signed messages from the payment provider; the shop comes from the website address")
  public void receive(@PathVariable String provider, @RequestHeader HttpHeaders headers, @RequestBody byte[] body) {
    providerMessages.receive(provider, headers, body);
  }

  /** One shared provider callback address; the tenant ID in the path chooses the shop. */
  @PostMapping("/api/v1/payments/webhook/{provider}/{tenantId}")
  @Operation(summary = "Signed messages from the payment provider; the tenant ID in the path chooses the shop")
  public void receiveForTenant(
      @PathVariable String provider, @PathVariable UUID tenantId, @RequestHeader HttpHeaders headers,
      @RequestBody byte[] body) {
    if (!TenantContext.requireId().equals(tenantId)) {
      throw ApiException.notFound();
    }
    providerMessages.receive(provider, headers, body);
  }
}

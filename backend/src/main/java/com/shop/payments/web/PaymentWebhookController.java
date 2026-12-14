package com.shop.payments.web;

import com.shop.payments.domain.ProviderMessages;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
  @Operation(summary = "Signed messages from the payment provider")
  public void receive(@PathVariable String provider, @RequestHeader HttpHeaders headers, @RequestBody byte[] body) {
    providerMessages.receive(provider, headers, body);
  }
}

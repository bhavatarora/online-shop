package com.shop.payments.simulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.shop.shared.ShopProperties;
import com.shop.shared.TenantContext;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;

/** The message really goes over the network, byte for byte as it was signed. */
class SimulatorWebhookTest {

  @Test
  void sendsTheSignedBytesToTheBackend() throws Exception {
    List<String> received = new ArrayList<>();
    HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", exchange -> {
      received.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
          + exchange.getRequestHeaders().getFirst("X-Signature") + " "
          + exchange.getRequestHeaders().getFirst("X-Shop-Host") + " "
          + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      exchange.sendResponseHeaders(received.size() == 1 ? 200 : 403, -1);
      exchange.close();
    });
    server.start();
    try {
      ShopProperties shopProperties = mock(ShopProperties.class);
      when(shopProperties.backendUrl()).thenReturn(URI.create("http://localhost:" + server.getAddress().getPort()));
      SimulatorWebhook simulatorWebhook = new SimulatorWebhook(shopProperties);
      byte[] body = "{\"amountPaise\":5}".getBytes(StandardCharsets.UTF_8);
      TenantContext.run(TenantContext.DEFAULT_TENANT, () -> simulatorWebhook.send(body, "abc"));
      assertThat(received).containsExactly("POST /api/v1/payments/webhook/simulator/"
          + TenantContext.DEFAULT_TENANT_ID + " abc null {\"amountPaise\":5}");
      assertThatThrownBy(() -> TenantContext.run(TenantContext.DEFAULT_TENANT, () -> simulatorWebhook.send(body, "abc")))
          .isInstanceOf(RestClientException.class);
    } finally {
      server.stop(0);
    }
  }
}

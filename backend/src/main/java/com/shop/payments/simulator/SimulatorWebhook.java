package com.shop.payments.simulator;

import com.shop.shared.ShopProperties;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Sends the simulator's messages over the network, as a real provider would. */
@Component
@ConditionalOnProperty(name = "shop.payments.provider", havingValue = "simulator")
class SimulatorWebhook {

  private final RestClient restClient;

  SimulatorWebhook(ShopProperties shopProperties) {
    var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
    factory.setReadTimeout(Duration.ofSeconds(10));
    this.restClient = RestClient.builder().requestFactory(factory).baseUrl(shopProperties.backendUrl()).build();
  }

  void send(byte[] body, String signature) {
    TenantInfo tenant = TenantContext.require();
    restClient.post().uri("/api/v1/payments/webhook/simulator/" + tenant.id()).contentType(MediaType.APPLICATION_JSON)
        .header(SimulatorGateway.SIGNATURE, signature).body(body).retrieve().toBodilessEntity();
  }
}

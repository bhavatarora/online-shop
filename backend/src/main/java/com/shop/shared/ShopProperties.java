package com.shop.shared;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Deployment settings (LLD section 7). The application refuses to start if {@code shop.environment} is missing, if
 * it is {@code local} and {@code shop.public-url} is not localhost, or if it is {@code production} with either
 * simulator.
 */
@ConfigurationProperties("shop")
public record ShopProperties(Environment environment, URI publicUrl, URI backendUrl, Login login, Payments payments) {

  public enum Environment { LOCAL, PRODUCTION }

  public enum LoginProvider { SIMULATOR, GOOGLE }

  public enum PaymentProvider { SIMULATOR, NONE }

  public record Login(LoginProvider provider) {}

  public record Payments(PaymentProvider provider) {}

  public ShopProperties {
    List<String> problems = new ArrayList<>();
    if (environment == null) {
      problems.add("shop.environment is required: local or production");
    }
    if (publicUrl == null || publicUrl.getHost() == null) {
      problems.add("shop.public-url must be a full address, such as http://localhost:3000");
    }
    if (login == null || login.provider() == null) {
      problems.add("shop.login.provider is required: simulator or google");
    }
    if (payments == null || payments.provider() == null) {
      problems.add("shop.payments.provider is required: simulator or none");
    }
    if (problems.isEmpty()) {
      boolean localhost = List.of("localhost", "127.0.0.1", "[::1]").contains(publicUrl.getHost());
      if (environment == Environment.LOCAL && !localhost) {
        problems.add("shop.environment is local, but shop.public-url " + publicUrl + " is not localhost");
      }
      if (environment == Environment.PRODUCTION && login.provider() == LoginProvider.SIMULATOR) {
        problems.add("The login simulator must not run in production");
      }
      if (environment == Environment.PRODUCTION && payments.provider() == PaymentProvider.SIMULATOR) {
        problems.add("The payment simulator must not run in production");
      }
    }
    if (!problems.isEmpty()) {
      throw new IllegalStateException("Unsafe or missing settings, the shop will not start: " + String.join("; ", problems));
    }
  }

  public boolean isLocal() {
    return environment == Environment.LOCAL;
  }
}

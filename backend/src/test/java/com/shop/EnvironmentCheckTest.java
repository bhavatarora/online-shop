package com.shop;

import static org.assertj.core.api.Assertions.assertThat;

import com.shop.shared.ShopProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** LLD section 11, step 1: unsafe environment combinations refuse to start. */
class EnvironmentCheckTest {

  @Configuration
  @EnableConfigurationProperties(ShopProperties.class)
  static class Config {}

  final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class)
      .withPropertyValues(
          "shop.session.customer-idle=2m", "shop.session.customer-max=10m", "shop.session.admin-idle=2m",
          "shop.session.admin-max=10m", "shop.session.recent-login=5m", "shop.session.activity-save-interval=15s");

  private ApplicationContextRunner with(String environment, String publicUrl, String login, String payments) {
    ApplicationContextRunner r = runner.withPropertyValues(
        "shop.public-url=" + publicUrl, "shop.login.provider=" + login, "shop.payments.provider=" + payments);
    return environment == null ? r : r.withPropertyValues("shop.environment=" + environment);
  }

  private void refuses(ApplicationContextRunner r, String reason) {
    r.run(context -> {
      assertThat(context).hasFailed();
      assertThat(context.getStartupFailure()).rootCause().hasMessageContaining(reason);
    });
  }

  @Test
  void localOnLocalhostStarts() {
    with("local", "http://localhost:3000", "simulator", "simulator")
        .run(context -> assertThat(context).hasNotFailed().getBean(ShopProperties.class)
            .satisfies(p -> assertThat(p.isLocal()).isTrue()));
  }

  @Test
  void productionWithGoogleAndNoPaymentProviderStarts() {
    with("production", "https://shop.example.in", "google", "none").run(context -> assertThat(context).hasNotFailed());
  }

  @Test
  void environmentIsRequired() {
    refuses(with(null, "http://localhost:3000", "simulator", "simulator"), "shop.environment is required");
  }

  @Test
  void localMustRunOnLocalhost() {
    refuses(with("local", "https://shop.example.in", "simulator", "simulator"), "is not localhost");
  }

  @Test
  void productionRefusesTheLoginSimulator() {
    refuses(with("production", "https://shop.example.in", "simulator", "none"), "login simulator");
  }

  @Test
  void sessionLimitsAreRequired() {
    new ApplicationContextRunner().withUserConfiguration(Config.class)
        .withPropertyValues("shop.environment=local", "shop.public-url=http://localhost:3000",
            "shop.login.provider=simulator", "shop.payments.provider=simulator")
        .run(context -> assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("shop.session needs"));
  }

  @Test
  void productionRefusesThePaymentSimulator() {
    refuses(with("production", "https://shop.example.in", "google", "simulator"), "payment simulator");
  }
}

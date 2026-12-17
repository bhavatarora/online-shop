package com.shop.payments.simulator;

import com.shop.payments.ProviderEvent;
import com.shop.payments.domain.PaymentGateway.PaymentState;
import com.shop.payments.simulator.SimulatorGateway.Message;
import com.shop.payments.simulator.SimulatorGateway.SimulatedPayment;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.json.JsonMapper;

/** The simulated payment page. Clearly titled "Test payment"; it never asks for card or bank details. */
@RestController
@RequestMapping("/api/v1/dev/pay/{ref}")
@ConditionalOnProperty(name = "shop.payments.provider", havingValue = "simulator")
@Hidden
class DevPayController {

  private static final Logger log = LoggerFactory.getLogger(DevPayController.class);

  private final SimulatorGateway simulatorGateway;
  private final SimulatorWebhook simulatorWebhook;
  private final JsonMapper jsonMapper;

  DevPayController(SimulatorGateway simulatorGateway, SimulatorWebhook simulatorWebhook, JsonMapper jsonMapper) {
    this.simulatorGateway = simulatorGateway;
    this.simulatorWebhook = simulatorWebhook;
    this.jsonMapper = jsonMapper;
  }

  @GetMapping(produces = MediaType.TEXT_HTML_VALUE)
  ResponseEntity<String> page(@PathVariable String ref, HttpServletRequest request) {
    SimulatedPayment payment = simulatorGateway.find(ref).orElseThrow(ApiException::notFound);
    return ResponseEntity.ok().contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
        .body(html(payment, request));
  }

  @PostMapping
  ResponseEntity<Void> choose(@PathVariable String ref, @RequestParam String choice) {
    SimulatedPayment payment = simulatorGateway.find(ref).orElseThrow(ApiException::notFound);
    switch (choice) {
      case "pay" -> finish(payment, PaymentState.PAID, ProviderEvent.PAYMENT_SUCCEEDED, 1);
      case "pay-repeated" -> finish(payment, PaymentState.PAID, ProviderEvent.PAYMENT_SUCCEEDED, 2);
      case "fail" -> finish(payment, PaymentState.FAILED, ProviderEvent.PAYMENT_FAILED, 1);
      case "none" -> { } // the customer comes back and nobody knows anything yet
      default -> throw new ApiException(ErrorCode.BAD_REQUEST);
    }
    return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(payment.returnUrl())).build();
  }

  private void finish(SimulatedPayment payment, PaymentState state, ProviderEvent type, int times) {
    if (!simulatorGateway.finish(payment.ref(), state)) {
      return;
    }
    byte[] body = jsonMapper.writeValueAsBytes(
        new Message("sim_" + UUID.randomUUID(), type, payment.ref(), null, payment.amountPaise()));
    for (int i = 0; i < times; i++) {
      try {
        simulatorWebhook.send(body, simulatorGateway.sign(body));
      } catch (RestClientException e) {
        log.warn("The simulated payment message did not arrive; the regular check will find the payment", e);
      }
    }
  }

  private static String html(SimulatedPayment payment, HttpServletRequest request) {
    CsrfToken csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
    String hidden = csrf == null ? "" : "<input type=\"hidden\" name=\"" + HtmlUtils.htmlEscape(csrf.getParameterName())
        + "\" value=\"" + HtmlUtils.htmlEscape(csrf.getToken()) + "\">";
    String actions = payment.status() == PaymentState.OPEN ? """
        <form method="post">%s
          <button class="main" name="choice" value="pay">Pay</button>
          <button name="choice" value="fail">Fail: the bank refuses the payment</button>
          <button name="choice" value="none">No response: go back without a result</button>
          <button name="choice" value="pay-repeated">Pay, and send the message to the shop twice</button>
        </form>""".formatted(hidden)
        : "<p>This payment is finished: %s.</p><p><a href=\"%s\">Back to the shop</a></p>".formatted(
            payment.status() == PaymentState.PAID ? "paid" : "failed", HtmlUtils.htmlEscape(payment.returnUrl()));
    return """
        <!doctype html>
        <html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Test payment</title><link rel="icon" href="/icon.svg">
        <style>
          body{font:16px/1.5 system-ui,sans-serif;color:#17211f;background:#f6f8f7;margin:0;padding:24px 16px}
          main{max-width:420px;margin:auto;background:#fff;border:1px solid #dde3e1;border-radius:8px;padding:24px}
          h1{font-size:24px;margin:0 0 4px} p{color:#5b6764;margin:0 0 16px}
          .amount{font-size:28px;font-weight:600;color:#17211f}
          button{width:100%%;min-height:44px;border:1px solid #dde3e1;border-radius:8px;background:#fff;margin:0 0 8px;
            padding:8px 12px;font:inherit;cursor:pointer} button:hover{border-color:#0f5b4f}
          .main{background:#0f5b4f;color:#fff;border:0}
        </style></head><body><main>
        <h1>Test payment</h1>
        <p>This is a test page for the shop on this computer, in place of a payment provider. No money is moved.</p>
        <p class="amount">₹%s</p>
        %s
        </main></body></html>
        """.formatted(rupees(payment.amountPaise()), actions);
  }

  private static String rupees(long paise) {
    NumberFormat format = NumberFormat.getNumberInstance(Locale.of("en", "IN"));
    format.setMinimumFractionDigits(paise % 100 == 0 ? 0 : 2);
    return format.format(paise / 100.0);
  }
}

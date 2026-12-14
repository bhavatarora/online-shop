package com.shop.payments.simulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import com.shop.Browser;
import com.shop.ShopTest;
import com.shop.TestOrders;
import com.shop.TestOrders.TestOrder;
import com.shop.payments.Payment;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentsApi;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;

/** From the payment page through the signed message to the paid payment. */
@ShopTest
@AutoConfigureMockMvc
class PaymentSimulatorTest {

  static final String WEBHOOK = "/api/v1/payments/webhook/simulator";
  static final long TOTAL = 149_950;

  @MockitoBean SimulatorWebhook simulatorWebhook;
  @Autowired SimulatorGateway simulatorGateway;
  @Autowired PaymentsApi paymentsApi;
  @Autowired MockMvc mockMvc;
  @Autowired JdbcClient jdbcClient;
  @Autowired TransactionTemplate transactionTemplate;

  Browser customer;
  TestOrder order;
  UUID payment;
  String page;

  @BeforeEach
  void aPaymentPage() {
    customer = new Browser(mockMvc);
    order = TestOrders.create(jdbcClient, TOTAL);
    payment = transactionTemplate.execute(t -> paymentsApi.startOnline(order.id(), order.accountId(), order.number(), TOTAL));
    TestOrders.belongsTo(jdbcClient, payment, order);
    String url = paymentsApi.paymentPage(payment);
    assertThat(url).startsWith("http://localhost:3000/api/v1/dev/pay/");
    page = url.substring("http://localhost:3000".length());
    doAnswer(call -> {
      assertThat(webhook(call.getArgument(0), call.getArgument(1)).getResponse().getStatus()).isEqualTo(200);
      return null;
    }).when(simulatorWebhook).send(any(), any());
  }

  @AfterEach
  void cleanUp() {
    TestOrders.deleteAll(jdbcClient);
    jdbcClient.sql("delete from payments.simulator_payment").update();
    jdbcClient.sql("delete from payments.simulator_refund").update();
  }

  /** As the provider calls: no cookies and no CSRF header, only the signature. */
  private MvcResult webhook(byte[] body, String signature) throws Exception {
    var request = MockMvcRequestBuilders.post(WEBHOOK).contentType("application/json").content(body);
    if (signature != null) {
      request.header("X-Signature", signature);
    }
    return mockMvc.perform(request).andReturn();
  }

  private MvcResult choose(String choice) throws Exception {
    return customer.perform(customer.withCsrf(MockMvcRequestBuilders.post(page).param("choice", choice)));
  }

  private Payment payment() {
    return paymentsApi.payments(order.id()).getFirst();
  }

  private long messages() {
    return jdbcClient.sql("select count(*) from payments.provider_message").query(Long.class).single();
  }

  private byte[] message(String eventId, long amount) {
    return ("{\"eventId\":\"" + eventId + "\",\"type\":\"PAYMENT_SUCCEEDED\",\"paymentRef\":\"" + payment
        + "\",\"amountPaise\":" + amount + "}").getBytes(StandardCharsets.UTF_8);
  }

  @Test
  void payingMarksThePaymentAsPaidAndBringsTheCustomerBack() throws Exception {
    MvcResult shown = customer.get(page);
    assertThat(shown.getResponse().getContentAsString(StandardCharsets.UTF_8)).contains("Test payment", "₹1,499.50");
    MvcResult paid = choose("pay");
    assertThat(paid.getResponse().getStatus()).isEqualTo(303);
    assertThat(paid.getResponse().getHeader("Location")).isEqualTo("http://localhost:3000/orders/" + order.number() + "/result");
    assertThat(payment().status()).isEqualTo(PaymentStatus.PAID);
    assertThat(payment().providerPaymentRef()).isEqualTo("simpay_" + payment);
    assertThat(customer.get(page).getResponse().getContentAsString(StandardCharsets.UTF_8)).contains("This payment is finished");
  }

  @Test
  void aRepeatedMessageIsProcessedOnce() throws Exception {
    choose("pay-repeated");
    assertThat(messages()).isEqualTo(1);
    assertThat(jdbcClient.sql("select count(*) from payments.payment_history where new_status = 'PAID'")
        .query(Long.class).single()).isEqualTo(1);
  }

  @Test
  void aRefusedPaymentCanBeTriedAgain() throws Exception {
    choose("fail");
    assertThat(payment().status()).isEqualTo(PaymentStatus.NOT_COMPLETED);
    choose("pay"); // this attempt is over
    assertThat(payment().status()).isEqualTo(PaymentStatus.NOT_COMPLETED);
    UUID second = transactionTemplate.execute(t -> paymentsApi.startOnline(order.id(), order.accountId(), order.number(), TOTAL));
    assertThat(second).isNotEqualTo(payment);
  }

  @Test
  void withoutAResponseNothingIsKnown() throws Exception {
    assertThat(choose("none").getResponse().getStatus()).isEqualTo(303);
    paymentsApi.checkWithProvider(payment);
    assertThat(payment().status()).isEqualTo(PaymentStatus.PENDING);
    assertThat(messages()).isZero();
  }

  @Test
  void aLostMessageIsFoundByAskingTheProvider() throws Exception {
    doThrow(new ResourceAccessException("refused")).when(simulatorWebhook).send(any(), any());
    assertThat(choose("pay").getResponse().getStatus()).isEqualTo(303);
    assertThat(payment().status()).isEqualTo(PaymentStatus.PENDING);
    paymentsApi.checkWithProvider(payment);
    assertThat(payment().status()).isEqualTo(PaymentStatus.PAID);
  }

  @Test
  void aWrongSignatureIsRefused() throws Exception {
    byte[] body = message("e1", TOTAL);
    String signature = simulatorGateway.sign(body);
    assertThat(webhook(body, null).getResponse().getStatus()).isEqualTo(403);
    assertThat(webhook(body, "00").getResponse().getStatus()).isEqualTo(403);
    assertThat(webhook(message("e1", TOTAL + 1), signature).getResponse().getStatus()).isEqualTo(403); // changed on the way
    assertThat(messages()).isZero();
    assertThat(payment().status()).isEqualTo(PaymentStatus.PENDING);
    assertThat(webhook(body, signature).getResponse().getStatus()).isEqualTo(200);
    assertThat(payment().status()).isEqualTo(PaymentStatus.PAID);
  }

  @Test
  void wrongAmountsUnknownPaymentsAndUnreadableMessagesDoNoHarm() throws Exception {
    byte[] wrongAmount = message("e1", 1);
    assertThat(webhook(wrongAmount, simulatorGateway.sign(wrongAmount)).getResponse().getStatus()).isEqualTo(200);
    byte[] unknown = new String(message("e2", TOTAL), StandardCharsets.UTF_8).replace(payment.toString(), "nobody")
        .getBytes(StandardCharsets.UTF_8);
    assertThat(webhook(unknown, simulatorGateway.sign(unknown)).getResponse().getStatus()).isEqualTo(200);
    byte[] unreadable = "{".getBytes(StandardCharsets.UTF_8);
    assertThat(webhook(unreadable, simulatorGateway.sign(unreadable)).getResponse().getStatus()).isEqualTo(400);
    assertThat(payment().status()).isEqualTo(PaymentStatus.PENDING);
    assertThat(mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/payments/webhook/other").contentType("application/json")
        .content("{}")).andReturn().getResponse().getStatus()).isEqualTo(404);
  }

  @Test
  void thePageNeedsTheCsrfTokenAndAKnownPayment() throws Exception {
    assertThat(mockMvc.perform(MockMvcRequestBuilders.post(page).param("choice", "pay")).andReturn().getResponse().getStatus())
        .isEqualTo(403);
    assertThat(customer.get("/api/v1/dev/pay/unknown").getResponse().getStatus()).isEqualTo(404);
    assertThat(payment().status()).isEqualTo(PaymentStatus.PENDING);
  }
}

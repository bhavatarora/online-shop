package com.shop.payments.simulator;

import com.shop.payments.PaymentProvider;
import com.shop.payments.ProviderEvent;
import com.shop.payments.domain.PaymentGateway;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.ShopProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * A payment provider for this computer only. It behaves like a real one: its own memory, a page where the customer pays,
 * signed messages, and refunds that take a moment.
 */
@Component
@ConditionalOnProperty(name = "shop.payments.provider", havingValue = "simulator")
class SimulatorGateway implements PaymentGateway {

  static final String SIGNATURE = "X-Signature";

  private final JdbcClient jdbcClient;
  private final JsonMapper jsonMapper;
  private final ShopProperties shopProperties;
  private final byte[] secret;

  SimulatorGateway(JdbcClient jdbcClient, JsonMapper jsonMapper, ShopProperties shopProperties) {
    String webhookSecret = shopProperties.payments().webhookSecret();
    if (webhookSecret == null || webhookSecret.isBlank()) {
      throw new IllegalStateException("shop.payments.webhook-secret is required with the payment simulator");
    }
    this.jdbcClient = jdbcClient;
    this.jsonMapper = jsonMapper;
    this.shopProperties = shopProperties;
    this.secret = webhookSecret.getBytes(StandardCharsets.UTF_8);
  }

  record Message(String eventId, ProviderEvent type, String paymentRef, String refundRef, long amountPaise) {}

  record SimulatedPayment(String ref, long amountPaise, String returnUrl, PaymentState status) {}

  @Override
  public PaymentProvider provider() {
    return PaymentProvider.SIMULATOR;
  }

  @Override
  public CreatedPayment create(UUID paymentId, String orderNumber, long amountPaise, String returnUrl) {
    String ref = paymentId.toString();
    jdbcClient.sql("""
            insert into payments.simulator_payment (ref, amount_paise, return_url, status)
            values (:ref, :amount, :returnUrl, 'OPEN') on conflict (tenant_id, ref) do nothing""")
        .param("ref", ref).param("amount", amountPaise).param("returnUrl", returnUrl).update();
    return new CreatedPayment(ref, shopProperties.siteUrl("/api/v1/dev/pay/" + ref));
  }

  @Override
  public PaymentResult check(String providerOrderRef) {
    SimulatedPayment p = find(providerOrderRef).orElseThrow(ApiException::notFound);
    return new PaymentResult(p.status(), p.status() == PaymentState.PAID ? paymentRef(p.ref()) : null, p.amountPaise());
  }

  Optional<SimulatedPayment> find(String ref) {
    return jdbcClient.sql("select * from payments.simulator_payment where ref = :ref").param("ref", ref)
        .query((rs, i) -> new SimulatedPayment(rs.getString("ref"), rs.getLong("amount_paise"), rs.getString("return_url"),
            PaymentState.valueOf(rs.getString("status")))).optional();
  }

  /** False if the payment was finished before. */
  boolean finish(String ref, PaymentState result) {
    return jdbcClient.sql("update payments.simulator_payment set status = :status where ref = :ref and status = 'OPEN'")
        .param("status", result.name()).param("ref", ref).update() == 1;
  }

  @Override
  public RefundResult refund(UUID refundId, String providerPaymentRef, long amountPaise) {
    jdbcClient.sql("""
            insert into payments.simulator_refund (ref, amount_paise, status) values (:ref, :amount, 'PROCESSING')
            on conflict (tenant_id, ref) do nothing""")
        .param("ref", refundId.toString()).param("amount", amountPaise).update();
    return new RefundResult(RefundState.PROCESSING, "simrefund_" + refundId, null);
  }

  @Override
  public RefundResult checkRefund(UUID refundId) {
    int known = jdbcClient.sql("update payments.simulator_refund set status = 'SENT' where ref = :ref")
        .param("ref", refundId.toString()).update();
    return known == 1 ? new RefundResult(RefundState.SENT, "simrefund_" + refundId, null)
        : new RefundResult(RefundState.FAILED, null, "The provider does not know this refund");
  }

  @Override
  public ProviderEventData verify(HttpHeaders headers, byte[] body) {
    String given = headers.getFirst(SIGNATURE);
    if (given == null || !MessageDigest.isEqual(
        sign(body).getBytes(StandardCharsets.US_ASCII), given.getBytes(StandardCharsets.US_ASCII))) {
      throw new ApiException(ErrorCode.FORBIDDEN, "Payment message with a wrong signature");
    }
    try {
      Message m = jsonMapper.readValue(body, Message.class);
      if (m.eventId() == null || m.type() == null) {
        throw new ApiException(ErrorCode.BAD_REQUEST, "Payment message without ID or type");
      }
      return new ProviderEventData(m.eventId(), m.type(), m.paymentRef(),
          m.paymentRef() == null ? null : paymentRef(m.paymentRef()),
          m.refundRef() == null ? null : UUID.fromString(m.refundRef()), m.amountPaise());
    } catch (JacksonException | IllegalArgumentException e) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "Payment message that cannot be read");
    }
  }

  String sign(byte[] body) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret, "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(body));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String paymentRef(String orderRef) {
    return "simpay_" + orderRef;
  }
}

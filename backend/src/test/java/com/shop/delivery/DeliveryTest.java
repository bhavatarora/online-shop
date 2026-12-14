package com.shop.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.shop.ShopTest;
import com.shop.TestOrders;
import com.shop.TestOrders.TestOrder;
import com.shop.settings.SettingsApi;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@ShopTest
class DeliveryTest {

  static final UUID ADMIN = UUID.randomUUID();

  @Autowired DeliveryApi deliveryApi;
  @Autowired SettingsApi settingsApi;
  @Autowired JdbcClient jdbcClient;
  @Autowired TransactionTemplate transactionTemplate;

  final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
  TestOrder order;

  @BeforeEach
  void createAnOrder() {
    order = TestOrders.create(jdbcClient, 100_000);
  }

  @AfterEach
  void cleanUp() {
    TestOrders.deleteAll(jdbcClient);
    settingsApi.update(Map.of("delivery.charge-paise", "2000", "delivery.free-from-paise", "50000"), null);
    jdbcClient.sql("delete from settings.setting_change").update();
  }

  private void tx(Runnable action) {
    transactionTemplate.executeWithoutResult(t -> action.run());
  }

  private void book() {
    tx(() -> deliveryApi.book(order.id(), order.accountId(), "Example Couriers", "EX1", "https://track.example.com/EX1", ADMIN));
  }

  private void pickUp() {
    tx(() -> deliveryApi.pickedUp(order.id(), Instant.now().minus(Duration.ofDays(3)), ADMIN));
  }

  private Shipment latest() {
    return deliveryApi.latestShipment(order.id()).orElseThrow();
  }

  private void refused(ErrorCode code, Runnable action) {
    assertThatThrownBy(() -> tx(action))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(code));
  }

  @Test
  void deliveryIsFreeFromTheConfiguredTotal() {
    assertThat(deliveryApi.chargePaise(49_999)).isEqualTo(2_000);
    assertThat(deliveryApi.chargePaise(50_000)).isZero();
    settingsApi.update(Map.of("delivery.charge-paise", "4900", "delivery.free-from-paise", "100000"), ADMIN);
    assertThat(deliveryApi.chargePaise(99_999)).isEqualTo(4_900);
    assertThat(deliveryApi.chargePaise(100_000)).isZero();
  }

  @Test
  void aParcelFromBookedToDelivered() {
    assertThat(deliveryApi.latestShipment(order.id())).isEmpty();
    book();
    assertThat(latest().status()).isEqualTo(ShipmentStatus.BOOKED);
    tx(() -> deliveryApi.book(order.id(), order.accountId(), "Other Couriers", "OT2", null, ADMIN)); // edited, not added
    assertThat(latest().courierName()).isEqualTo("Other Couriers");
    assertThat(latest().trackingUrl()).isNull();

    pickUp();
    tx(() -> deliveryApi.attemptFailed(order.id(), "Nobody at home", ADMIN));
    tx(() -> deliveryApi.delivered(order.id(), today, ADMIN));
    assertThat(latest().status()).isEqualTo(ShipmentStatus.DELIVERED);
    assertThat(latest().deliveredOn()).isEqualTo(today);
    assertThat(latest().pickedUpAt()).isNotNull();
    assertThat(jdbcClient.sql("select string_agg(new_status::text, ' ' order by id) from delivery.shipment_history")
        .query(String.class).single()).isEqualTo("BOOKED BOOKED PICKED_UP ATTEMPT_FAILED DELIVERED");
  }

  @Test
  void aParcelCanOnlyDoWhatFitsItsStatus() {
    refused(ErrorCode.STATUS_CHANGED, () -> deliveryApi.pickedUp(order.id(), Instant.now(), ADMIN)); // not booked
    book();
    refused(ErrorCode.STATUS_CHANGED, () -> deliveryApi.attemptFailed(order.id(), "x", ADMIN));
    refused(ErrorCode.STATUS_CHANGED, () -> deliveryApi.delivered(order.id(), today, ADMIN));
    pickUp();
    refused(ErrorCode.STATUS_CHANGED,
        () -> deliveryApi.book(order.id(), order.accountId(), "Second", "S2", null, ADMIN)); // one is on its way
    tx(() -> deliveryApi.cancelBooking(order.id(), ADMIN)); // nothing to cancel
    assertThat(latest().status()).isEqualTo(ShipmentStatus.PICKED_UP);
    tx(() -> deliveryApi.notDelivered(order.id(), ShipmentStatus.RETURNED, "Refused", ADMIN));
    refused(ErrorCode.STATUS_CHANGED, () -> deliveryApi.delivered(order.id(), today, ADMIN));

    book(); // sent again: a second parcel
    assertThat(latest().status()).isEqualTo(ShipmentStatus.BOOKED);
    tx(() -> deliveryApi.cancelBooking(order.id(), ADMIN));
    assertThat(latest().status()).isEqualTo(ShipmentStatus.CANCELLED);
  }

  @Test
  void checksDatesNotesAndAddresses() {
    refused(ErrorCode.VALIDATION_FAILED, () -> deliveryApi.book(order.id(), order.accountId(), " ", "1", null, ADMIN));
    for (String url : new String[] {"http://track.example.com", "javascript:alert(1)", "https://", "track"}) {
      refused(ErrorCode.VALIDATION_FAILED, () -> deliveryApi.book(order.id(), order.accountId(), "A", "1", url, ADMIN));
    }
    book();
    refused(ErrorCode.VALIDATION_FAILED, () -> deliveryApi.pickedUp(order.id(), Instant.now().plusSeconds(60), ADMIN));
    pickUp();
    refused(ErrorCode.VALIDATION_FAILED, () -> deliveryApi.delivered(order.id(), today.plusDays(1), ADMIN));
    refused(ErrorCode.VALIDATION_FAILED, () -> deliveryApi.delivered(order.id(), today.minusDays(5), ADMIN));
    refused(ErrorCode.VALIDATION_FAILED, () -> deliveryApi.attemptFailed(order.id(), " ", ADMIN));
    refused(ErrorCode.VALIDATION_FAILED, () -> deliveryApi.notDelivered(order.id(), ShipmentStatus.DELIVERED, "x", ADMIN));
  }

  @Test
  void mistakesCanBeCorrected() {
    book();
    pickUp();
    tx(() -> deliveryApi.undoPickup(order.id(), "Wrong order", ADMIN));
    assertThat(latest().status()).isEqualTo(ShipmentStatus.BOOKED);
    assertThat(latest().pickedUpAt()).isNull();
    pickUp();
    tx(() -> deliveryApi.delivered(order.id(), today, ADMIN));
    tx(() -> deliveryApi.correctDeliveryDate(order.id(), today.minusDays(1), "Was yesterday", ADMIN));
    assertThat(latest().deliveredOn()).isEqualTo(today.minusDays(1));
    tx(() -> deliveryApi.undoOutcome(order.id(), "Other parcel", ADMIN));
    assertThat(latest().status()).isEqualTo(ShipmentStatus.PICKED_UP);
    assertThat(latest().deliveredOn()).isNull();
  }

  @Test
  void changesNeedATransaction() {
    assertThatThrownBy(() -> deliveryApi.book(order.id(), order.accountId(), "A", "1", null, ADMIN))
        .isInstanceOf(IllegalTransactionStateException.class);
  }
}

package com.shop.delivery.domain;

import com.shop.delivery.DeliveryApi;
import com.shop.delivery.DeliverySettings;
import com.shop.delivery.Shipment;
import com.shop.delivery.ShipmentStatus;
import com.shop.settings.SettingsApi;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.Ids;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class DeliveryService implements DeliveryApi {

  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

  private final ServiceAreaService serviceAreaService;
  private final SettingsApi settingsApi;
  private final JdbcClient jdbcClient;
  private final Clock clock;

  DeliveryService(ServiceAreaService serviceAreaService, SettingsApi settingsApi, JdbcClient jdbcClient, Clock clock) {
    this.serviceAreaService = serviceAreaService;
    this.settingsApi = settingsApi;
    this.jdbcClient = jdbcClient;
    this.clock = clock;
  }

  @Override
  public boolean delivers(String pinCode) {
    return serviceAreaService.active(pinCode);
  }

  @Override
  @Transactional(readOnly = true)
  public long chargePaise(long itemsTotalPaise) {
    return itemsTotalPaise >= settingsApi.number(DeliverySettings.FREE_FROM_PAISE)
        ? 0 : settingsApi.number(DeliverySettings.CHARGE_PAISE);
  }

  @Override
  public void addServiceAreas(List<String> pinCodes, String areaName, UUID actorId) {
    serviceAreaService.add(pinCodes, areaName, actorId);
  }

  @Override
  public boolean noServiceAreasYet() {
    return serviceAreaService.isEmpty();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Shipment> latestShipment(UUID orderId) {
    return jdbcClient.sql("select * from delivery.shipment where order_id = :orderId order by id desc limit 1")
        .param("orderId", orderId).query(DeliveryService::shipment).optional();
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void book(
      UUID orderId, UUID accountId, String courierName, String trackingNumber, String trackingUrl, UUID actorId) {
    List<FieldError> errors = new ArrayList<>();
    String courier = required(courierName, "courierName", 80, errors);
    String number = required(trackingNumber, "trackingNumber", 80, errors);
    String url = trackingUrl == null || trackingUrl.isBlank() ? null : trackingUrl.trim();
    if (url != null && !isHttps(url)) {
      errors.add(new FieldError("trackingUrl", "Enter a full address starting with https://"));
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    Shipment booked = latestShipment(orderId).filter(s -> s.status() == ShipmentStatus.BOOKED).orElse(null);
    UUID id = booked == null ? Ids.newId() : booked.id();
    int changed = booked == null
        ? jdbcClient.sql("""
              insert into delivery.shipment (id, order_id, account_id, status, courier_name, tracking_number, tracking_url)
              values (:id, :orderId, :accountId, 'BOOKED', :courier, :number, cast(:url as varchar))
              on conflict (order_id) where status in ('BOOKED', 'PICKED_UP', 'ATTEMPT_FAILED') do nothing""")
            .param("id", id).param("orderId", orderId).param("accountId", accountId)
            .param("courier", courier).param("number", number).param("url", url).update()
        : jdbcClient.sql("""
              update delivery.shipment
              set courier_name = :courier, tracking_number = :number, tracking_url = cast(:url as varchar), updated_at = now()
              where id = :id and status = 'BOOKED'""")
            .param("id", id).param("courier", courier).param("number", number).param("url", url).update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED); // another parcel is on its way
    }
    addHistory(id, booked == null ? null : ShipmentStatus.BOOKED, ShipmentStatus.BOOKED, courier + " " + number, actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void pickedUp(UUID orderId, Instant at, UUID actorId) {
    if (at == null || at.isAfter(clock.instant())) {
      throw invalid("pickedUpAt", "Enter when it was picked up; not in the future");
    }
    change(orderId, Set.of(ShipmentStatus.BOOKED), ShipmentStatus.PICKED_UP, at, null, null, actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void attemptFailed(UUID orderId, String note, UUID actorId) {
    Shipment s = current(orderId);
    change(orderId, Set.of(ShipmentStatus.PICKED_UP, ShipmentStatus.ATTEMPT_FAILED), ShipmentStatus.ATTEMPT_FAILED,
        s.pickedUpAt(), null, reason(note, "note"), actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void delivered(UUID orderId, LocalDate on, UUID actorId) {
    Shipment s = current(orderId);
    checkDeliveryDate(s, on);
    change(orderId, Set.of(ShipmentStatus.PICKED_UP, ShipmentStatus.ATTEMPT_FAILED), ShipmentStatus.DELIVERED,
        s.pickedUpAt(), on, null, actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void notDelivered(UUID orderId, ShipmentStatus outcome, String note, UUID actorId) {
    if (outcome != ShipmentStatus.RETURNED && outcome != ShipmentStatus.LOST) {
      throw invalid("outcome", "Choose returned or lost");
    }
    Shipment s = current(orderId);
    change(orderId, Set.of(ShipmentStatus.PICKED_UP, ShipmentStatus.ATTEMPT_FAILED), outcome, s.pickedUpAt(), null,
        reason(note, "note"), actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void cancelBooking(UUID orderId, UUID actorId) {
    if (latestShipment(orderId).filter(s -> s.status() == ShipmentStatus.BOOKED).isPresent()) {
      change(orderId, Set.of(ShipmentStatus.BOOKED), ShipmentStatus.CANCELLED, null, null, null, actorId);
    }
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void undoPickup(UUID orderId, String reason, UUID actorId) {
    change(orderId, Set.of(ShipmentStatus.PICKED_UP, ShipmentStatus.ATTEMPT_FAILED), ShipmentStatus.BOOKED, null, null,
        reason(reason, "reason"), actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void undoOutcome(UUID orderId, String reason, UUID actorId) {
    Shipment s = current(orderId);
    change(orderId, Set.of(ShipmentStatus.DELIVERED, ShipmentStatus.RETURNED, ShipmentStatus.LOST),
        ShipmentStatus.PICKED_UP, s.pickedUpAt(), null, reason(reason, "reason"), actorId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void correctDeliveryDate(UUID orderId, LocalDate on, String reason, UUID actorId) {
    Shipment s = current(orderId);
    checkDeliveryDate(s, on);
    change(orderId, Set.of(ShipmentStatus.DELIVERED), ShipmentStatus.DELIVERED, s.pickedUpAt(), on,
        reason(reason, "reason"), actorId);
  }

  private Shipment current(UUID orderId) {
    return latestShipment(orderId).orElseThrow(() -> new ApiException(ErrorCode.STATUS_CHANGED));
  }

  private void change(
      UUID orderId, Set<ShipmentStatus> from, ShipmentStatus to, Instant pickedUpAt, LocalDate deliveredOn, String reason,
      UUID actorId) {
    Shipment s = current(orderId);
    int changed = !from.contains(s.status()) ? 0 : jdbcClient.sql("""
            update delivery.shipment
            set status = cast(:to as delivery.shipment_status), picked_up_at = :pickedUpAt, delivered_on = :deliveredOn,
                updated_at = now()
            where id = :id and status = cast(:from as delivery.shipment_status)""")
        .param("to", to.name()).param("from", s.status().name()).param("id", s.id())
        .param("pickedUpAt", pickedUpAt == null ? null : pickedUpAt.atOffset(ZoneOffset.UTC), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
        .param("deliveredOn", deliveredOn, java.sql.Types.DATE)
        .update();
    if (changed == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    addHistory(s.id(), s.status(), to, reason, actorId);
  }

  private void addHistory(UUID shipmentId, ShipmentStatus from, ShipmentStatus to, String reason, UUID actorId) {
    jdbcClient.sql("""
            insert into delivery.shipment_history (id, shipment_id, old_status, new_status, source, reason, actor_id)
            values (:id, :shipmentId, cast(:from as delivery.shipment_status), cast(:to as delivery.shipment_status),
                    'ADMIN', cast(:reason as varchar), cast(:actorId as uuid))""")
        .param("id", Ids.newId()).param("shipmentId", shipmentId).param("from", from == null ? null : from.name())
        .param("to", to.name()).param("reason", reason).param("actorId", actorId == null ? null : actorId.toString())
        .update();
  }

  /** From the day of the pickup to today, as the calendar shows it in India. */
  private void checkDeliveryDate(Shipment s, LocalDate on) {
    LocalDate pickedUp = s.pickedUpAt() == null ? null : LocalDate.ofInstant(s.pickedUpAt(), INDIA);
    if (on == null || on.isAfter(LocalDate.ofInstant(clock.instant(), INDIA)) || (pickedUp != null && on.isBefore(pickedUp))) {
      throw invalid("deliveredOn", "From the day of the pickup to today");
    }
  }

  private static String reason(String text, String field) {
    List<FieldError> errors = new ArrayList<>();
    String reason = required(text, field, 300, errors);
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    return reason;
  }

  private static String required(String text, String field, int max, List<FieldError> errors) {
    String t = text == null ? "" : text.trim();
    if (t.isEmpty()) {
      errors.add(new FieldError(field, "Required"));
    } else if (t.length() > max) {
      errors.add(new FieldError(field, "At most " + max + " characters"));
    }
    return t;
  }

  private static boolean isHttps(String url) {
    try {
      URI uri = URI.create(url);
      return url.length() <= 500 && url.startsWith("https://") && uri.getHost() != null;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private static ApiException invalid(String field, String message) {
    return ApiException.validation(List.of(new FieldError(field, message)));
  }

  private static Shipment shipment(ResultSet rs, int row) throws SQLException {
    var pickedUp = rs.getTimestamp("picked_up_at");
    return new Shipment(rs.getObject("id", UUID.class), rs.getObject("order_id", UUID.class),
        ShipmentStatus.valueOf(rs.getString("status")), rs.getString("courier_name"), rs.getString("tracking_number"),
        rs.getString("tracking_url"), pickedUp == null ? null : pickedUp.toInstant(),
        rs.getObject("delivered_on", LocalDate.class));
  }
}

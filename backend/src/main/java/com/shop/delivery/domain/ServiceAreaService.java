package com.shop.delivery.domain;

import com.shop.settings.SettingsApi;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.IndianFormats;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every change is recorded with the settings, under {@code delivery.pin.<code>}. */
@Service
public class ServiceAreaService {

  public static final int MAX_AT_ONCE = 1000;

  private final JdbcClient jdbcClient;
  private final SettingsApi settingsApi;

  ServiceAreaService(JdbcClient jdbcClient, SettingsApi settingsApi) {
    this.jdbcClient = jdbcClient;
    this.settingsApi = settingsApi;
  }

  public record ServiceArea(String pinCode, @Schema(types = {"string", "null"}) String areaName, boolean active) {

    private String recorded() {
      return (active ? "active" : "inactive") + (areaName == null ? "" : ", " + areaName);
    }
  }

  @Transactional(readOnly = true)
  public Page<ServiceArea> page(String q, PageQuery query) {
    String text = q == null ? "" : q.trim().toLowerCase();
    String like = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    String where = " from delivery.service_area where pin_code like :start escape '\\'"
        + " or lower(coalesce(area_name, '')) like :part escape '\\'";
    long total = jdbcClient.sql("select count(*)" + where).param("start", like + "%").param("part", "%" + like + "%")
        .query(Long.class).single();
    List<ServiceArea> items = jdbcClient.sql("select *" + where + " order by pin_code limit :limit offset :offset")
        .param("start", like + "%").param("part", "%" + like + "%")
        .param("limit", query.size()).param("offset", query.offset()).query(ServiceAreaService::area).list();
    return Page.of(items, query, total);
  }

  @Transactional(readOnly = true)
  boolean active(String pinCode) {
    return jdbcClient.sql("select exists (select 1 from delivery.service_area where pin_code = :pin and active)")
        .param("pin", pinCode).query(Boolean.class).single();
  }

  @Transactional(readOnly = true)
  boolean isEmpty() {
    return !jdbcClient.sql("select exists (select 1 from delivery.service_area)").query(Boolean.class).single();
  }

  @Transactional
  public void add(List<String> pinCodes, String areaName, UUID actorId) {
    List<FieldError> errors = new ArrayList<>();
    String name = name(areaName, errors);
    TreeSet<String> pins = new TreeSet<>();
    List<String> wrong = new ArrayList<>();
    for (String pin : pinCodes == null ? List.<String>of() : pinCodes) {
      String p = pin == null ? "" : pin.trim();
      if (IndianFormats.isPinCode(p)) {
        pins.add(p);
      } else {
        wrong.add(p.length() > 20 ? p.substring(0, 20) + "…" : p);
      }
    }
    if (!wrong.isEmpty()) {
      errors.add(new FieldError("pinCodes", "Not a PIN code: " + String.join(", ", wrong.stream().limit(10).toList())
          + (wrong.size() > 10 ? " and " + (wrong.size() - 10) + " more" : "")));
    } else if (pins.isEmpty()) {
      errors.add(new FieldError("pinCodes", "Enter at least one PIN code"));
    } else if (pins.size() > MAX_AT_ONCE) {
      errors.add(new FieldError("pinCodes", "At most 1,000 at a time"));
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    Map<String, ServiceArea> known = new HashMap<>();
    jdbcClient.sql("select * from delivery.service_area where pin_code in (:pins) order by pin_code for update")
        .param("pins", pins).query(ServiceAreaService::area).list().forEach(a -> known.put(a.pinCode(), a));
    for (String pin : pins) {
      ServiceArea before = known.get(pin);
      save(before, new ServiceArea(pin, name == null && before != null ? before.areaName() : name, true), actorId);
    }
  }

  @Transactional
  public void change(String pinCode, String areaName, boolean active, UUID actorId) {
    List<FieldError> errors = new ArrayList<>();
    String name = name(areaName, errors);
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    ServiceArea before = jdbcClient.sql("select * from delivery.service_area where pin_code = :pin for update")
        .param("pin", pinCode).query(ServiceAreaService::area).optional().orElseThrow(ApiException::notFound);
    save(before, new ServiceArea(pinCode, name, active), actorId);
  }

  private void save(ServiceArea before, ServiceArea after, UUID actorId) {
    if (Objects.equals(before, after)) {
      return;
    }
    jdbcClient.sql("""
            insert into delivery.service_area (pin_code, area_name, active)
            values (:pin, cast(:name as varchar), :active)
            on conflict (tenant_id, pin_code) do update
            set area_name = excluded.area_name, active = excluded.active, updated_at = now()""")
        .param("pin", after.pinCode()).param("name", after.areaName()).param("active", after.active()).update();
    settingsApi.recordChange("delivery.pin." + after.pinCode(), before == null ? null : before.recorded(),
        after.recorded(), actorId);
  }

  private static String name(String areaName, List<FieldError> errors) {
    String name = areaName == null || areaName.isBlank() ? null : areaName.trim();
    if (name != null && name.length() > 100) {
      errors.add(new FieldError("areaName", "At most 100 characters"));
    }
    return name;
  }

  private static ServiceArea area(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new ServiceArea(rs.getString("pin_code"), rs.getString("area_name"), rs.getBoolean("active"));
  }
}

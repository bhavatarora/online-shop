package com.shop.settings.data;

import com.shop.shared.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "settings", name = "setting")
public class SettingEntity {

  @Id
  private UUID id;

  @Column(name = "key", nullable = false, length = 60)
  private String key;

  @Column(nullable = false)
  private String value;

  @Column(name = "updated_by")
  private UUID updatedBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected SettingEntity() {}

  public SettingEntity(String key, String value, UUID actorId, Instant now) {
    this.id = Ids.newId();
    this.key = key;
    this.value = value;
    this.updatedBy = actorId;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public String key() {
    return key;
  }

  public String value() {
    return value;
  }

  public void change(String value, UUID actorId, Instant now) {
    this.value = value;
    this.updatedBy = actorId;
    this.updatedAt = now;
  }
}

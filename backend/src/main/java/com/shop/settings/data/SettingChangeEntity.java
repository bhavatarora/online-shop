package com.shop.settings.data;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** History: rows are only added. */
@Entity
@Table(schema = "settings", name = "setting_change")
public class SettingChangeEntity {

  @Id
  private UUID id;

  @Column(name = "key", nullable = false, length = 60)
  private String key;

  @Column(name = "old_value")
  private String oldValue;

  @Column(name = "new_value")
  private String newValue;

  @Column(name = "actor_id")
  private UUID actorId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected SettingChangeEntity() {}

  public SettingChangeEntity(UUID id, String key, String oldValue, String newValue, UUID actorId, Instant now) {
    this.id = id;
    this.key = key;
    this.oldValue = oldValue;
    this.newValue = newValue;
    this.actorId = actorId;
    this.createdAt = now;
  }

  public UUID id() {
    return id;
  }

  public String key() {
    return key;
  }

  public String oldValue() {
    return oldValue;
  }

  public String newValue() {
    return newValue;
  }

  public UUID actorId() {
    return actorId;
  }

  public Instant createdAt() {
    return createdAt;
  }
}

package com.shop.identity.data;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** History: rows are only added; an empty actor means the system. */
@Entity
@Table(schema = "identity", name = "user_history")
public class UserHistoryEntity {

  /** identity.user_action */
  public enum Action { BLOCKED, UNBLOCKED, ROLE_CHANGED, DELETED }

  @Id
  private UUID id;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(nullable = false, columnDefinition = "identity.user_action")
  private Action action;

  @Column(length = 200)
  private String reason;

  @Column(name = "actor_id")
  private UUID actorId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected UserHistoryEntity() {}

  public UserHistoryEntity(UUID id, UUID userId, Action action, String reason, UUID actorId, Instant now) {
    this.id = id;
    this.userId = userId;
    this.action = action;
    this.reason = reason;
    this.actorId = actorId;
    this.createdAt = now;
  }
}

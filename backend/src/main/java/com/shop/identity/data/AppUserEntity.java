package com.shop.identity.data;

import com.shop.identity.UserRole;
import com.shop.identity.UserStatus;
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

@Entity
@Table(schema = "identity", name = "app_user")
public class AppUserEntity {

  @Id
  private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(nullable = false, columnDefinition = "identity.user_role")
  private UserRole role;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(nullable = false, columnDefinition = "identity.user_status")
  private UserStatus status;

  @Column(name = "last_login_at")
  private Instant lastLoginAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected AppUserEntity() {}

  public AppUserEntity(UUID id, UUID accountId, UserRole role, Instant now) {
    this.id = id;
    this.accountId = accountId;
    this.role = role;
    this.status = UserStatus.ACTIVE;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public UUID id() {
    return id;
  }

  public UUID accountId() {
    return accountId;
  }

  public UserRole role() {
    return role;
  }

  public UserStatus status() {
    return status;
  }

  public void loggedIn(UserRole role, Instant now) {
    this.role = role;
    this.lastLoginAt = now;
    this.updatedAt = now;
  }
}

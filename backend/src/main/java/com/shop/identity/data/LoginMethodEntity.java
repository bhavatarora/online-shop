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

@Entity
@Table(schema = "identity", name = "login_method")
public class LoginMethodEntity {

  /** identity.login_provider */
  public enum Provider { GOOGLE }

  @Id
  private UUID id;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(nullable = false, columnDefinition = "identity.login_provider")
  private Provider provider;

  /** Google's permanent ID for the person ("sub"). */
  @Column(name = "provider_subject", nullable = false, length = 255)
  private String providerSubject;

  @Column(nullable = false, length = 254)
  private String email;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected LoginMethodEntity() {}

  public LoginMethodEntity(UUID id, UUID userId, Provider provider, String subject, String email, Instant now) {
    this.id = id;
    this.userId = userId;
    this.provider = provider;
    this.providerSubject = subject;
    this.email = email;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public UUID userId() {
    return userId;
  }

  public String email() {
    return email;
  }

  public void changeEmail(String email, Instant now) {
    this.email = email;
    this.updatedAt = now;
  }
}

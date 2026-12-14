package com.shop.customer.data;

import com.shop.customer.AccountSource;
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
@Table(schema = "customer", name = "account")
public class AccountEntity {

  @Id
  private UUID id;

  @Column(length = 100)
  private String name;

  @Column(name = "contact_email", length = 254)
  private String contactEmail;

  @Column(length = 15)
  private String phone;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(nullable = false, columnDefinition = "customer.account_source")
  private AccountSource source;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "deleted_at")
  private Instant deletedAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected AccountEntity() {}

  public AccountEntity(UUID id, String name, String contactEmail, AccountSource source, UUID createdBy, Instant now) {
    this.id = id;
    this.name = name;
    this.contactEmail = contactEmail;
    this.source = source;
    this.createdBy = createdBy;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public UUID id() {
    return id;
  }

  public String name() {
    return name;
  }

  public String contactEmail() {
    return contactEmail;
  }

  public String phone() {
    return phone;
  }

  public void changeProfile(String name, String phone, Instant now) {
    this.name = name;
    this.phone = phone;
    this.updatedAt = now;
  }

  public void changeContactEmail(String email, Instant now) {
    this.contactEmail = email;
    this.updatedAt = now;
  }
}

package com.shop.customer.data;

import com.shop.customer.IndianState;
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
@Table(schema = "customer", name = "address")
public class AddressEntity {

  @Id
  private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "recipient_name", nullable = false, length = 100)
  private String recipientName;

  @Column(nullable = false, length = 15)
  private String phone;

  @Column(nullable = false, length = 150)
  private String line1;

  @Column(length = 150)
  private String line2;

  @Column(length = 100)
  private String landmark;

  @Column(nullable = false, length = 80)
  private String city;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(nullable = false, columnDefinition = "customer.indian_state")
  private IndianState state;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "pin_code", nullable = false, length = 6)
  private String pinCode;

  @Column(name = "is_default", nullable = false)
  private boolean isDefault;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected AddressEntity() {}

  public AddressEntity(UUID id, UUID accountId, Instant now) {
    this.id = id;
    this.accountId = accountId;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public void change(
      String recipientName, String phone, String line1, String line2, String landmark, String city, IndianState state,
      String pinCode, Instant now) {
    this.recipientName = recipientName;
    this.phone = phone;
    this.line1 = line1;
    this.line2 = line2;
    this.landmark = landmark;
    this.city = city;
    this.state = state;
    this.pinCode = pinCode;
    this.updatedAt = now;
  }

  public void markDefault(boolean isDefault, Instant now) {
    this.isDefault = isDefault;
    this.updatedAt = now;
  }

  public UUID id() { return id; }
  public UUID accountId() { return accountId; }
  public String recipientName() { return recipientName; }
  public String phone() { return phone; }
  public String line1() { return line1; }
  public String line2() { return line2; }
  public String landmark() { return landmark; }
  public String city() { return city; }
  public IndianState state() { return state; }
  public String pinCode() { return pinCode; }
  public boolean isDefault() { return isDefault; }
}

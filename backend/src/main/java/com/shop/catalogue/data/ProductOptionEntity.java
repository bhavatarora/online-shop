package com.shop.catalogue.data;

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

/** A size or a colour of one product. */
@Entity
@Table(schema = "catalogue", name = "product_option")
public class ProductOptionEntity {

  public enum Kind { SIZE, COLOUR }

  @Id
  private UUID id;

  @Column(name = "product_id", nullable = false)
  private UUID productId;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(nullable = false, columnDefinition = "catalogue.option_kind")
  private Kind kind;

  @Column(nullable = false, length = 40)
  private String value;

  @Column(name = "sort_order", nullable = false)
  private short sortOrder;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ProductOptionEntity() {}

  public ProductOptionEntity(UUID id, UUID productId, Kind kind, Instant now) {
    this.id = id;
    this.productId = productId;
    this.kind = kind;
    this.createdAt = now;
  }

  public void change(String value, int sortOrder, Instant now) {
    if (!value.equals(this.value) || sortOrder != this.sortOrder) {
      this.value = value;
      this.sortOrder = (short) sortOrder;
      this.updatedAt = now;
    }
    if (this.updatedAt == null) {
      this.updatedAt = now;
    }
  }

  public UUID id() { return id; }
  public UUID productId() { return productId; }
  public Kind kind() { return kind; }
  public String value() { return value; }
  public int sortOrder() { return sortOrder; }
}

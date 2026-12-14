package com.shop.catalogue.data;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One sellable combination of a size and a colour (either may be empty). Never deleted; switched off instead. */
@Entity
@Table(schema = "catalogue", name = "product_variant")
public class ProductVariantEntity {

  @Id
  private UUID id;

  @Column(name = "product_id", nullable = false)
  private UUID productId;

  @Column(name = "size_id")
  private UUID sizeId;

  @Column(name = "colour_id")
  private UUID colourId;

  @Column(length = 40)
  private String sku;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ProductVariantEntity() {}

  public ProductVariantEntity(UUID id, UUID productId, UUID sizeId, UUID colourId, Instant now) {
    this.id = id;
    this.productId = productId;
    this.sizeId = sizeId;
    this.colourId = colourId;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public void change(String sku, boolean active, Instant now) {
    this.sku = sku;
    this.active = active;
    this.updatedAt = now;
  }

  public UUID id() { return id; }
  public UUID productId() { return productId; }
  public UUID sizeId() { return sizeId; }
  public UUID colourId() { return colourId; }
  public String sku() { return sku; }
  public boolean active() { return active; }
}

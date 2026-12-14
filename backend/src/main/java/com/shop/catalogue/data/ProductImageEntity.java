package com.shop.catalogue.data;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "catalogue", name = "product_image")
public class ProductImageEntity {

  @Id
  private UUID id;

  @Column(name = "product_id", nullable = false)
  private UUID productId;

  @Column(name = "colour_id")
  private UUID colourId;

  @Column(name = "storage_key", nullable = false, length = 200)
  private String storageKey;

  @Column(name = "alt_text", nullable = false, length = 150)
  private String altText;

  @Column(nullable = false)
  private int width;

  @Column(nullable = false)
  private int height;

  @Column(name = "sort_order", nullable = false)
  private short sortOrder;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ProductImageEntity() {}

  public ProductImageEntity(UUID id, UUID productId, String storageKey, int width, int height, Instant now) {
    this.id = id;
    this.productId = productId;
    this.storageKey = storageKey;
    this.width = width;
    this.height = height;
    this.createdAt = now;
  }

  public void change(UUID colourId, String altText, int sortOrder, Instant now) {
    this.colourId = colourId;
    this.altText = altText;
    this.sortOrder = (short) sortOrder;
    this.updatedAt = now;
  }

  public UUID id() { return id; }
  public UUID productId() { return productId; }
  public UUID colourId() { return colourId; }
  public String storageKey() { return storageKey; }
  public String altText() { return altText; }
  public int width() { return width; }
  public int height() { return height; }
  public int sortOrder() { return sortOrder; }
}

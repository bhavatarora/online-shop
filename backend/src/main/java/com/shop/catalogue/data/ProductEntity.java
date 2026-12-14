package com.shop.catalogue.data;

import com.shop.catalogue.ProductStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(schema = "catalogue", name = "product")
public class ProductEntity {

  @Id
  private UUID id;

  @Column(nullable = false, length = 150)
  private String name;

  @Column(nullable = false, length = 180)
  private String slug;

  @Column(nullable = false)
  private String description;

  @Column(nullable = false, length = 300)
  private String keywords;

  @Column(name = "search_text", nullable = false)
  private String searchText;

  @Column(name = "mrp_paise", nullable = false)
  private long mrpPaise;

  @Column(name = "discount_percent", nullable = false)
  private short discountPercent;

  @Column(name = "price_paise", nullable = false)
  private long pricePaise;

  @Column(name = "country_of_origin", length = 60)
  private String countryOfOrigin;

  @Column(name = "manufacturer_details", length = 300)
  private String manufacturerDetails;

  @Column(name = "net_quantity", length = 60)
  private String netQuantity;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(nullable = false, columnDefinition = "catalogue.product_status")
  private ProductStatus status;

  @Column(name = "featured_rank")
  private Short featuredRank;

  @Column(name = "first_published_at")
  private Instant firstPublishedAt;

  /** Two admins editing the same product: the second save with an old version is refused. */
  @Version
  @Column(nullable = false)
  private Integer version;

  @Column(name = "updated_by", nullable = false)
  private UUID updatedBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ProductEntity() {}

  public ProductEntity(UUID id, Instant now) {
    this.id = id;
    this.status = ProductStatus.DRAFT;
    this.createdAt = now;
  }

  public void change(
      String name, String slug, String description, String keywords, String searchText, long mrpPaise,
      int discountPercent, long pricePaise, String countryOfOrigin, String manufacturerDetails, String netQuantity,
      Integer featuredRank, UUID adminId, Instant now) {
    this.name = name;
    this.slug = slug;
    this.description = description;
    this.keywords = keywords;
    this.searchText = searchText;
    this.mrpPaise = mrpPaise;
    this.discountPercent = (short) discountPercent;
    this.pricePaise = pricePaise;
    this.countryOfOrigin = countryOfOrigin;
    this.manufacturerDetails = manufacturerDetails;
    this.netQuantity = netQuantity;
    this.featuredRank = featuredRank == null ? null : featuredRank.shortValue();
    this.updatedBy = adminId;
    this.updatedAt = now;
  }

  public UUID id() { return id; }
  public String name() { return name; }
  public String slug() { return slug; }
  public String description() { return description; }
  public String keywords() { return keywords; }
  public long mrpPaise() { return mrpPaise; }
  public int discountPercent() { return discountPercent; }
  public long pricePaise() { return pricePaise; }
  public String countryOfOrigin() { return countryOfOrigin; }
  public String manufacturerDetails() { return manufacturerDetails; }
  public String netQuantity() { return netQuantity; }
  public ProductStatus status() { return status; }
  public Integer featuredRank() { return featuredRank == null ? null : featuredRank.intValue(); }
  public Instant firstPublishedAt() { return firstPublishedAt; }
  public int version() { return version == null ? 0 : version; }
  public Instant updatedAt() { return updatedAt; }
}

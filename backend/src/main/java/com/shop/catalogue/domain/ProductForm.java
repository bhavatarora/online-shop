package com.shop.catalogue.domain;

import com.shop.catalogue.ProductStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * The whole product as the admin form sends and receives it. Entries without an ID are new. Variants name their size
 * and colour by value. {@code pricePaise} and {@code images} are only in answers.
 */
public record ProductForm(
    @Schema(types = {"string", "null"}, format = "uuid") UUID id,
    @Schema(types = {"integer", "null"}) Integer version,
    @Schema(types = {"string", "null"}) ProductStatus status,
    @Schema(types = {"string", "null"}) String slug,
    String name,
    String description,
    String keywords,
    long mrpPaise,
    int discountPercent,
    @Schema(types = {"integer", "null"}) Long pricePaise,
    @Schema(types = {"integer", "null"}) Integer featuredRank,
    @Schema(types = {"string", "null"}) String countryOfOrigin,
    @Schema(types = {"string", "null"}) String manufacturerDetails,
    @Schema(types = {"string", "null"}) String netQuantity,
    List<Option> sizes,
    List<Option> colours,
    List<Variant> variants,
    @Schema(types = {"array", "null"}) List<Image> images) {

  public record Option(@Schema(types = {"string", "null"}, format = "uuid") UUID id, String value) {}

  public record Variant(
      @Schema(types = {"string", "null"}, format = "uuid") UUID id,
      @Schema(types = {"string", "null"}) String size,
      @Schema(types = {"string", "null"}) String colour,
      @Schema(types = {"string", "null"}) String sku,
      boolean active) {}

  /** A product photo; {@code baseUrl} plus /400.jpg, /800.jpg or /1600.jpg. */
  public record Image(
      UUID id, String baseUrl, String alt, int width, int height,
      @Schema(types = {"string", "null"}, format = "uuid") UUID colourId) {}
}

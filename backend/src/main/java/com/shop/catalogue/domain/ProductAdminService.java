package com.shop.catalogue.domain;

import com.shop.catalogue.Price;
import com.shop.catalogue.ProductStatus;
import com.shop.catalogue.SearchText;
import com.shop.catalogue.data.ProductEntity;
import com.shop.catalogue.data.ProductImageRepository;
import com.shop.catalogue.data.ProductOptionEntity;
import com.shop.catalogue.data.ProductOptionEntity.Kind;
import com.shop.catalogue.data.ProductOptionRepository;
import com.shop.catalogue.data.ProductRepository;
import com.shop.catalogue.data.ProductVariantEntity;
import com.shop.catalogue.data.ProductVariantRepository;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.Ids;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductAdminService {

  public static final int MAX_SIZES = 20;
  public static final int MAX_COLOURS = 20;
  public static final int MAX_VARIANTS = 100;

  private final ProductRepository productRepository;
  private final ProductOptionRepository productOptionRepository;
  private final ProductVariantRepository productVariantRepository;
  private final ProductImageRepository productImageRepository;
  private final ProductPhotoService productPhotoService;
  private final JdbcClient jdbcClient;
  private final Clock clock;

  ProductAdminService(
      ProductRepository productRepository,
      ProductOptionRepository productOptionRepository,
      ProductVariantRepository productVariantRepository,
      ProductImageRepository productImageRepository,
      ProductPhotoService productPhotoService,
      JdbcClient jdbcClient,
      Clock clock) {
    this.productRepository = productRepository;
    this.productOptionRepository = productOptionRepository;
    this.productVariantRepository = productVariantRepository;
    this.productImageRepository = productImageRepository;
    this.productPhotoService = productPhotoService;
    this.jdbcClient = jdbcClient;
    this.clock = clock;
  }

  @Transactional
  public ProductForm create(ProductForm form, UUID adminId) {
    ProductEntity product = new ProductEntity(Ids.newId(), clock.instant());
    save(product, form, List.of(), List.of(), adminId);
    return get(product.id());
  }

  @Transactional
  public ProductForm update(UUID id, ProductForm form, UUID adminId) {
    ProductEntity product = lock(id, form.version());
    save(product, form, productOptionRepository.ofProduct(id), productVariantRepository.ofProduct(id), adminId);
    return get(id);
  }

  @Transactional
  public ProductForm publish(UUID id, Integer version, UUID adminId) {
    lock(id, version);
    checkReady(id, productVariantRepository.ofProduct(id).stream().anyMatch(ProductVariantEntity::active));
    if (productRepository.publish(id, adminId, clock.instant()) == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    return get(id);
  }

  @Transactional
  public ProductForm archive(UUID id, Integer version, UUID adminId) {
    lock(id, version);
    if (productRepository.archive(id, adminId, clock.instant()) == 0) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    return get(id);
  }

  private ProductEntity lock(UUID id, Integer version) {
    ProductEntity product = productRepository.lock(id).orElseThrow(ApiException::notFound);
    if (version == null || version != product.version()) {
      throw new ApiException(ErrorCode.VERSION_CONFLICT);
    }
    return product;
  }

  public enum Requirement { VARIANT, IMAGE }

  public record NotReady(List<Requirement> missing) {}

  private void checkReady(UUID productId, boolean hasActiveVariant) {
    List<Requirement> missing = new ArrayList<>();
    if (!hasActiveVariant) {
      missing.add(Requirement.VARIANT);
    }
    if (productImageRepository.countByProductId(productId) == 0) {
      missing.add(Requirement.IMAGE);
    }
    if (!missing.isEmpty()) {
      throw new ApiException(ErrorCode.PRODUCT_NOT_READY, "Missing: " + missing, new NotReady(missing));
    }
  }

  @Transactional(readOnly = true)
  public ProductForm get(UUID id) {
    ProductEntity p = productRepository.findById(id).orElseThrow(ApiException::notFound);
    List<ProductOptionEntity> options = productOptionRepository.ofProduct(id);
    Map<UUID, String> values = new HashMap<>();
    options.forEach(o -> values.put(o.id(), o.value()));
    List<ProductForm.Option> sizes = options.stream().filter(o -> o.kind() == Kind.SIZE)
        .map(o -> new ProductForm.Option(o.id(), o.value())).toList();
    List<ProductForm.Option> colours = options.stream().filter(o -> o.kind() == Kind.COLOUR)
        .map(o -> new ProductForm.Option(o.id(), o.value())).toList();
    List<ProductForm.Variant> variants = productVariantRepository.ofProduct(id).stream()
        .map(v -> new ProductForm.Variant(v.id(), values.get(v.sizeId()), values.get(v.colourId()), v.sku(), v.active()))
        .toList();
    return new ProductForm(p.id(), p.version(), p.status(), p.slug(), p.name(), p.description(), p.keywords(),
        p.mrpPaise(), p.discountPercent(), p.pricePaise(), p.featuredRank(), p.countryOfOrigin(),
        p.manufacturerDetails(), p.netQuantity(), sizes, colours, variants,
        productPhotoService.of(id));
  }

  public long pricePreview(long mrpPaise, int discountPercent) {
    List<FieldError> errors = new ArrayList<>();
    checkPrice(mrpPaise, discountPercent, errors);
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    return Price.of(mrpPaise, discountPercent);
  }

  private void save(
      ProductEntity product, ProductForm form, List<ProductOptionEntity> savedOptions,
      List<ProductVariantEntity> savedVariants, UUID adminId) {
    Instant now = clock.instant();
    List<FieldError> errors = new ArrayList<>();

    String name = text(form.name());
    if (name == null) {
      errors.add(new FieldError("name", "Enter the product name"));
    } else if (name.length() > 150) {
      errors.add(new FieldError("name", "At most 150 characters"));
    }
    String description = text(form.description());
    if (description == null) {
      errors.add(new FieldError("description", "Enter a description"));
    }
    String keywords = optional(form.keywords(), "keywords", 300, errors);
    checkPrice(form.mrpPaise(), form.discountPercent(), errors);
    Integer featuredRank = form.featuredRank();
    if (featuredRank != null && (featuredRank < 1 || featuredRank > Short.MAX_VALUE)) {
      errors.add(new FieldError("featuredRank", "Use a position from 1"));
    }
    String country = optional(form.countryOfOrigin(), "countryOfOrigin", 60, errors);
    String maker = optional(form.manufacturerDetails(), "manufacturerDetails", 300, errors);
    String netQuantity = optional(form.netQuantity(), "netQuantity", 60, errors);

    Map<UUID, ProductOptionEntity> savedById = new HashMap<>();
    savedOptions.forEach(o -> savedById.put(o.id(), o));
    List<OptionLine> sizes = options(form.sizes(), Kind.SIZE, "sizes", MAX_SIZES, savedById, errors);
    List<OptionLine> colours = options(form.colours(), Kind.COLOUR, "colours", MAX_COLOURS, savedById, errors);
    List<VariantLine> variants = variants(form.variants(), sizes, colours, savedVariants, errors);

    // An option that is no longer in the form is removed, but only if no variant or photo uses it.
    Set<UUID> keptOptionIds = new HashSet<>();
    sizes.forEach(o -> { if (o.id != null) keptOptionIds.add(o.id); });
    colours.forEach(o -> { if (o.id != null) keptOptionIds.add(o.id); });
    List<ProductOptionEntity> removed = savedOptions.stream().filter(o -> !keptOptionIds.contains(o.id())).toList();
    for (ProductOptionEntity o : removed) {
      boolean usedByVariant = savedVariants.stream()
          .anyMatch(v -> o.id().equals(v.sizeId()) || o.id().equals(v.colourId()));
      boolean usedByImage = jdbcClient.sql("select exists (select 1 from catalogue.product_image where colour_id = :id)")
          .param("id", o.id()).query(Boolean.class).single();
      if (usedByVariant || usedByImage) {
        String field = o.kind() == Kind.SIZE ? "sizes" : "colours";
        errors.add(new FieldError(field, "“" + o.value() + "” is used by a "
            + (usedByVariant ? "saved variant; switch the variant off instead" : "photo")));
      }
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    if (product.status() == ProductStatus.PUBLISHED) {
      checkReady(product.id(), variants.stream().anyMatch(VariantLine::active));
    }

    long price = Price.of(form.mrpPaise(), form.discountPercent());
    String slug = product.firstPublishedAt() != null ? product.slug() : uniqueSlug(name, product.id());
    List<String> activeColours = variants.stream().filter(v -> v.active && v.colour != null)
        .map(v -> v.colour.value).distinct().toList();
    product.change(name, slug, description, keywords == null ? "" : keywords,
        SearchText.forProduct(name, keywords, activeColours), form.mrpPaise(), form.discountPercent(), price, country,
        maker, netQuantity, featuredRank, adminId, now);
    productRepository.saveAndFlush(product);

    // Options: removed ones first; renamed ones through a temporary value, so swapping two values cannot clash.
    productOptionRepository.deleteAll(removed);
    productOptionRepository.flush();
    List<OptionLine> all = new ArrayList<>(sizes);
    all.addAll(colours);
    for (OptionLine line : all) {
      if (line.entity != null && !line.entity.value().equals(line.value)) {
        line.entity.change("~" + line.entity.id(), line.sortOrder, now);
      }
    }
    productOptionRepository.flush();
    for (OptionLine line : all) {
      if (line.entity == null) {
        line.entity = new ProductOptionEntity(Ids.newId(), product.id(), line.kind, now);
      }
      line.entity.change(line.value, line.sortOrder, now);
      productOptionRepository.save(line.entity);
    }
    productOptionRepository.flush();

    for (VariantLine v : variants) {
      ProductVariantEntity entity = v.saved != null ? v.saved : new ProductVariantEntity(Ids.newId(), product.id(),
          v.size == null ? null : v.size.entity.id(), v.colour == null ? null : v.colour.entity.id(), now);
      entity.change(v.sku, v.active, now);
      productVariantRepository.save(entity);
    }
    try {
      productVariantRepository.flush();
    } catch (DataIntegrityViolationException e) {
      if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("product_variant_tenant_sku_key")) {
        throw new ApiException(ErrorCode.SKU_ALREADY_USED);
      }
      throw e;
    }
  }

  private static void checkPrice(long mrpPaise, int discountPercent, List<FieldError> errors) {
    if (mrpPaise < Price.MIN_MRP_PAISE || mrpPaise > Price.MAX_MRP_PAISE) {
      errors.add(new FieldError("mrpPaise", "The MRP must be from ₹1 to ₹10,00,000"));
      return;
    }
    if (discountPercent < 0 || discountPercent > Price.MAX_DISCOUNT_PERCENT) {
      errors.add(new FieldError("discountPercent", "The discount must be from 0 to 90%"));
    } else if (Price.of(mrpPaise, discountPercent) < Price.MIN_MRP_PAISE) {
      errors.add(new FieldError("discountPercent", "With this discount the price would be below ₹1"));
    }
  }

  private static final class OptionLine {
    final UUID id;
    final Kind kind;
    final String value;
    final int sortOrder;
    ProductOptionEntity entity;

    OptionLine(UUID id, Kind kind, String value, int sortOrder, ProductOptionEntity entity) {
      this.id = id;
      this.kind = kind;
      this.value = value;
      this.sortOrder = sortOrder;
      this.entity = entity;
    }
  }

  private record VariantLine(ProductVariantEntity saved, OptionLine size, OptionLine colour, String sku, boolean active) {}

  private static List<OptionLine> options(
      List<ProductForm.Option> given, Kind kind, String field, int max, Map<UUID, ProductOptionEntity> saved,
      List<FieldError> errors) {
    List<ProductForm.Option> list = given == null ? List.of() : given;
    if (list.size() > max) {
      errors.add(new FieldError(field, "At most " + max));
    }
    List<OptionLine> lines = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < list.size(); i++) {
      ProductForm.Option o = list.get(i);
      String path = field + "[" + i + "]";
      String value = text(o.value());
      if (value == null) {
        errors.add(new FieldError(path + ".value", "Enter a value"));
        continue;
      }
      if (value.length() > 40) {
        errors.add(new FieldError(path + ".value", "At most 40 characters"));
        continue;
      }
      if (!seen.add(value.toLowerCase(Locale.ROOT))) {
        errors.add(new FieldError(path + ".value", "“" + value + "” is listed twice"));
        continue;
      }
      ProductOptionEntity entity = null;
      if (o.id() != null) {
        entity = saved.get(o.id());
        if (entity == null || entity.kind() != kind) {
          errors.add(new FieldError(path + ".id", "Not an option of this product"));
          continue;
        }
      }
      lines.add(new OptionLine(o.id(), kind, value, i, entity));
    }
    return lines;
  }

  private static List<VariantLine> variants(
      List<ProductForm.Variant> given, List<OptionLine> sizes, List<OptionLine> colours,
      List<ProductVariantEntity> saved, List<FieldError> errors) {
    List<ProductForm.Variant> list = new ArrayList<>(given == null ? List.of() : given);
    boolean noOptions = sizes.isEmpty() && colours.isEmpty();
    if (list.isEmpty() && noOptions && saved.isEmpty()) {
      list.add(new ProductForm.Variant(null, null, null, null, true)); // the default variant
    }
    if (list.size() > MAX_VARIANTS) {
      errors.add(new FieldError("variants", "At most " + MAX_VARIANTS + " variants"));
    }
    Map<UUID, ProductVariantEntity> savedById = new LinkedHashMap<>();
    saved.forEach(v -> savedById.put(v.id(), v));
    Set<UUID> sent = new HashSet<>();
    Set<String> combinations = new HashSet<>();
    Set<String> skus = new HashSet<>();
    List<VariantLine> lines = new ArrayList<>();
    int activeDefaults = 0;

    for (int i = 0; i < list.size(); i++) {
      ProductForm.Variant v = list.get(i);
      String path = "variants[" + i + "]";
      OptionLine size = find(sizes, v.size());
      OptionLine colour = find(colours, v.colour());
      if (text(v.size()) != null && size == null) {
        errors.add(new FieldError(path + ".size", "“" + v.size() + "” is not one of the sizes"));
        continue;
      }
      if (text(v.colour()) != null && colour == null) {
        errors.add(new FieldError(path + ".colour", "“" + v.colour() + "” is not one of the colours"));
        continue;
      }
      if (v.active() && !sizes.isEmpty() && size == null) {
        errors.add(new FieldError(path + ".size", "Every variant on sale needs a size"));
      }
      if (v.active() && !colours.isEmpty() && colour == null) {
        errors.add(new FieldError(path + ".colour", "Every variant on sale needs a colour"));
      }
      if (v.active() && size == null && colour == null) {
        activeDefaults++;
      }
      String combination = (size == null ? "" : size.value.toLowerCase(Locale.ROOT)) + "|"
          + (colour == null ? "" : colour.value.toLowerCase(Locale.ROOT));
      if (!combinations.add(combination)) {
        errors.add(new FieldError(path, "This size and colour are listed twice"));
      }
      String sku = text(v.sku());
      if (sku != null && sku.length() > 40) {
        errors.add(new FieldError(path + ".sku", "At most 40 characters"));
      } else if (sku != null && !skus.add(sku)) {
        errors.add(new FieldError(path + ".sku", "This SKU is listed twice"));
      }

      ProductVariantEntity existing = null;
      if (v.id() != null) {
        existing = savedById.get(v.id());
        if (existing == null) {
          errors.add(new FieldError(path + ".id", "Not a variant of this product"));
          continue;
        }
        sent.add(v.id());
        // A saved variant keeps its size and colour; it cannot switch to another option.
        if (!sameOption(existing.sizeId(), size) || !sameOption(existing.colourId(), colour)) {
          errors.add(new FieldError(path, "A saved variant cannot change its size or colour; switch it off and add a new one"));
        }
      }
      lines.add(new VariantLine(existing, size, colour, sku, v.active()));
    }
    for (UUID id : savedById.keySet()) {
      if (!sent.contains(id)) {
        errors.add(new FieldError("variants", "Every saved variant must be sent; switch one off instead of leaving it out"));
        break;
      }
    }
    if (noOptions && activeDefaults != 1) {
      errors.add(new FieldError("variants", "A product without sizes or colours has exactly one variant on sale"));
    }
    return lines;
  }

  private static boolean sameOption(UUID savedOptionId, OptionLine line) {
    return Objects.equals(savedOptionId, line == null ? null : line.id);
  }

  private static OptionLine find(List<OptionLine> options, String value) {
    String v = text(value);
    if (v == null) {
      return null;
    }
    return options.stream().filter(o -> o.value.equalsIgnoreCase(v)).findFirst().orElse(null);
  }

  private String uniqueSlug(String name, UUID productId) {
    String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
    if (base.isEmpty()) {
      base = "product-" + productId.toString().replace("-", "").substring(20);
    }
    if (base.length() > 170) {
      base = base.substring(0, 170).replaceAll("-+$", "");
    }
    String slug = base;
    for (int n = 2; productRepository.slugTaken(slug, productId); n++) {
      slug = base + "-" + n;
    }
    return slug;
  }

  private static String text(String value) {
    if (value == null) {
      return null;
    }
    String t = value.trim();
    return t.isEmpty() ? null : t;
  }

  private static String optional(String value, String field, int max, List<FieldError> errors) {
    String t = text(value);
    if (t != null && t.length() > max) {
      errors.add(new FieldError(field, "At most " + max + " characters"));
    }
    return t;
  }
}

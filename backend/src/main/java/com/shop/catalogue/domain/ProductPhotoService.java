package com.shop.catalogue.domain;

import com.shop.catalogue.ImageProperties;
import com.shop.catalogue.ProductStatus;
import com.shop.catalogue.data.ProductEntity;
import com.shop.catalogue.data.ProductImageEntity;
import com.shop.catalogue.data.ProductImageRepository;
import com.shop.catalogue.data.ProductOptionEntity;
import com.shop.catalogue.data.ProductOptionEntity.Kind;
import com.shop.catalogue.data.ProductOptionRepository;
import com.shop.catalogue.data.ProductRepository;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.Ids;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Photo changes lock the product row, like saving and publishing, but leave its version alone: an admin can add photos
 * while the product form is open and still save the form.
 */
@Service
public class ProductPhotoService {

  public static final int MAX_PHOTOS = 20;

  private static final Logger log = LoggerFactory.getLogger(ProductPhotoService.class);

  private final ProductRepository productRepository;
  private final ProductOptionRepository productOptionRepository;
  private final ProductImageRepository productImageRepository;
  private final PhotoProcessor photoProcessor;
  private final ImageStorage imageStorage;
  private final ImageProperties imageProperties;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;

  ProductPhotoService(
      ProductRepository productRepository,
      ProductOptionRepository productOptionRepository,
      ProductImageRepository productImageRepository,
      PhotoProcessor photoProcessor,
      ImageStorage imageStorage,
      ImageProperties imageProperties,
      TransactionTemplate transactionTemplate,
      Clock clock) {
    this.productRepository = productRepository;
    this.productOptionRepository = productOptionRepository;
    this.productImageRepository = productImageRepository;
    this.photoProcessor = photoProcessor;
    this.imageStorage = imageStorage;
    this.imageProperties = imageProperties;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
  }

  /** Without a colour, the photo belongs to all colours. */
  public record PhotoLine(
      UUID id, @Schema(types = {"string", "null"}, format = "uuid") UUID colourId, String alt) {}

  @Transactional(readOnly = true)
  public List<ProductForm.Image> of(UUID productId) {
    return productImageRepository.ofProduct(productId).stream()
        .map(i -> new ProductForm.Image(i.id(), imageProperties.url(i.storageKey()), i.altText(), i.width(), i.height(),
            i.colourId()))
        .toList();
  }

  /**
   * Not one transaction: no database connection is held while the photo is processed. The files are written before the
   * row, so a row never points at missing files.
   */
  public List<ProductForm.Image> add(UUID productId, byte[] upload, UUID colourId, UUID adminId) {
    if (!productRepository.existsById(productId)) {
      throw ApiException.notFound();
    }
    checkCanAdd(productId, colourId);
    PhotoProcessor.Photo photo = photoProcessor.process(upload);

    UUID imageId = Ids.newId();
    String storageKey = "products/" + productId + "/" + imageId;
    try {
      photo.files().forEach((width, jpeg) -> imageStorage.save(storageKey, width, jpeg));
      return transactionTemplate.execute(tx -> {
        ProductEntity product = productRepository.lock(productId).orElseThrow(ApiException::notFound);
        checkCanAdd(productId, colourId); // again, now that no other change can happen in between
        int last = productImageRepository.ofProduct(productId).stream()
            .mapToInt(ProductImageEntity::sortOrder).max().orElse(-1);
        Instant now = clock.instant();
        ProductImageEntity image =
            new ProductImageEntity(imageId, productId, storageKey, photo.width(), photo.height(), now);
        image.change(colourId, product.name(), last + 1, now);
        productImageRepository.saveAndFlush(image);
        productRepository.photosChanged(productId, adminId, now);
        return of(productId);
      });
    } catch (RuntimeException e) {
      deleteFiles(storageKey);
      throw e;
    }
  }

  @Transactional
  public List<ProductForm.Image> arrange(UUID productId, List<PhotoLine> lines, UUID adminId) {
    productRepository.lock(productId).orElseThrow(ApiException::notFound);
    Map<UUID, ProductImageEntity> saved = new HashMap<>();
    productImageRepository.ofProduct(productId).forEach(i -> saved.put(i.id(), i));
    Set<UUID> sent = new HashSet<>();
    lines.forEach(l -> sent.add(l.id()));
    if (lines.size() != saved.size() || !sent.equals(saved.keySet())) {
      throw new ApiException(ErrorCode.VERSION_CONFLICT); // someone added or deleted a photo
    }
    Set<UUID> colours = colourIds(productId);
    List<FieldError> errors = new ArrayList<>();
    for (int i = 0; i < lines.size(); i++) {
      String alt = trimmed(lines.get(i).alt());
      if (alt.isEmpty()) {
        errors.add(new FieldError("[" + i + "].alt", "Describe the photo"));
      } else if (alt.length() > 150) {
        errors.add(new FieldError("[" + i + "].alt", "At most 150 characters"));
      }
      if (lines.get(i).colourId() != null && !colours.contains(lines.get(i).colourId())) {
        errors.add(new FieldError("[" + i + "].colourId", "Not a colour of this product"));
      }
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    Instant now = clock.instant();
    for (int i = 0; i < lines.size(); i++) {
      PhotoLine line = lines.get(i);
      saved.get(line.id()).change(line.colourId(), trimmed(line.alt()), i, now);
    }
    productImageRepository.flush();
    productRepository.photosChanged(productId, adminId, now);
    return of(productId);
  }

  /** The files are deleted after the commit, so a row never points at missing files. */
  public List<ProductForm.Image> delete(UUID productId, UUID imageId, UUID adminId) {
    String storageKey = transactionTemplate.execute(tx -> {
      ProductEntity product = productRepository.lock(productId).orElseThrow(ApiException::notFound);
      List<ProductImageEntity> images = productImageRepository.ofProduct(productId);
      ProductImageEntity image = images.stream().filter(i -> i.id().equals(imageId)).findFirst()
          .orElseThrow(ApiException::notFound);
      if (product.status() == ProductStatus.PUBLISHED && images.size() == 1) {
        throw new ApiException(ErrorCode.LAST_IMAGE);
      }
      productImageRepository.delete(image);
      productImageRepository.flush();
      productRepository.photosChanged(productId, adminId, clock.instant());
      return image.storageKey();
    });
    deleteFiles(storageKey);
    return of(productId);
  }

  private void checkCanAdd(UUID productId, UUID colourId) {
    if (productImageRepository.countByProductId(productId) >= MAX_PHOTOS) {
      throw ApiException.validation(List.of(new FieldError("file", "At most " + MAX_PHOTOS + " photos")));
    }
    if (colourId != null && !colourIds(productId).contains(colourId)) {
      throw ApiException.validation(List.of(new FieldError("colourId", "Not a colour of this product")));
    }
  }

  private Set<UUID> colourIds(UUID productId) {
    return productOptionRepository.ofProduct(productId).stream().filter(o -> o.kind() == Kind.COLOUR)
        .map(ProductOptionEntity::id).collect(Collectors.toSet());
  }

  private static String trimmed(String text) {
    return text == null ? "" : text.trim();
  }

  private void deleteFiles(String storageKey) {
    try {
      imageStorage.deleteAll(storageKey);
    } catch (RuntimeException e) {
      log.warn("Photo files {} are no longer used but could not be deleted", storageKey, e);
    }
  }
}

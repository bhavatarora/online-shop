package com.shop.catalogue.web;

import com.shop.catalogue.domain.ImageStorage;
import com.shop.shared.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Public")
class MediaController {

  private final ImageStorage imageStorage;

  MediaController(ImageStorage imageStorage) {
    this.imageStorage = imageStorage;
  }

  /** The files of a photo never change, so browsers may keep them for a year. */
  @GetMapping("/api/v1/media/products/{productId}/{imageId}/{width}.jpg")
  @Operation(summary = "A product photo, 400, 800 or 1600 pixels wide")
  public ResponseEntity<Resource> photo(
      @PathVariable UUID productId, @PathVariable UUID imageId, @PathVariable int width) {
    Resource file = imageStorage.open("products/" + productId + "/" + imageId, width).orElseThrow(ApiException::notFound);
    return ResponseEntity.ok()
        .contentType(MediaType.IMAGE_JPEG)
        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
        .body(file);
  }
}

package com.shop.catalogue;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where photos are stored, and the address browsers load them from. */
@ConfigurationProperties("shop.images")
public record ImageProperties(Path folder, String baseUrl) {

  public ImageProperties {
    if (folder == null || baseUrl == null || baseUrl.isBlank()) {
      throw new IllegalStateException("shop.images needs folder and base-url");
    }
  }

  /** Browsers add /400.jpg, /800.jpg or /1600.jpg. */
  public String url(String storageKey) {
    return baseUrl + "/" + storageKey;
  }
}

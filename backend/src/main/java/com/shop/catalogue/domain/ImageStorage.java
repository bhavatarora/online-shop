package com.shop.catalogue.domain;

import java.util.Optional;
import org.springframework.core.io.Resource;

/** The files of a photo, one per width. All access to photo files goes through here. */
public interface ImageStorage {

  void save(String storageKey, int width, byte[] jpeg);

  Optional<Resource> open(String storageKey, int width);

  void deleteAll(String storageKey);
}

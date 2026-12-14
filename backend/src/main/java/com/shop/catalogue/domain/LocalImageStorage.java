package com.shop.catalogue.domain;

import com.shop.catalogue.ImageProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

@Component
@EnableConfigurationProperties(ImageProperties.class)
class LocalImageStorage implements ImageStorage {

  private final Path root;

  LocalImageStorage(ImageProperties imageProperties) {
    this.root = imageProperties.folder().toAbsolutePath().normalize();
  }

  @Override
  public void save(String storageKey, int width, byte[] jpeg) {
    try {
      Path file = file(storageKey, width);
      Files.createDirectories(file.getParent());
      Files.write(file, jpeg);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public Optional<Resource> open(String storageKey, int width) {
    Path file = file(storageKey, width);
    return Files.isRegularFile(file) ? Optional.of(new FileSystemResource(file)) : Optional.empty();
  }

  @Override
  public void deleteAll(String storageKey) {
    try {
      FileSystemUtils.deleteRecursively(folder(storageKey));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Path file(String storageKey, int width) {
    return folder(storageKey).resolve(width + ".jpg");
  }

  private Path folder(String storageKey) {
    Path folder = root.resolve(storageKey).normalize();
    if (!folder.startsWith(root) || folder.equals(root)) {
      throw new IllegalArgumentException("Not a storage key: " + storageKey);
    }
    return folder;
  }
}

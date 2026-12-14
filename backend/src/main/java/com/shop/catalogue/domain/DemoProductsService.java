package com.shop.catalogue.domain;

import com.shop.catalogue.DemoProducts;
import com.shop.catalogue.data.ProductRepository;
import com.shop.catalogue.domain.ProductPhotoService.PhotoLine;
import com.shop.shared.Money;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Uses the same services as the admin pages, so the demo products follow the same rules. */
@Service
class DemoProductsService implements DemoProducts {

  /** Nobody in particular changed them. */
  private static final UUID SYSTEM = new UUID(0, 0);

  private final ProductRepository productRepository;
  private final ProductAdminService productAdminService;
  private final ProductPhotoService productPhotoService;
  private final JsonMapper jsonMapper;

  DemoProductsService(
      ProductRepository productRepository, ProductAdminService productAdminService,
      ProductPhotoService productPhotoService, JsonMapper jsonMapper) {
    this.productRepository = productRepository;
    this.productAdminService = productAdminService;
    this.productPhotoService = productPhotoService;
    this.jsonMapper = jsonMapper;
  }

  /** Sizes and colours that are not in {@code stock} are not made in that combination. */
  record DemoProduct(
      String name, String keywords, String description, String netQuantity, int mrpRupees, int discountPercent,
      Integer featured, List<String> sizes, List<String> colours, List<DemoStock> stock, List<DemoPhoto> photos) {}

  record DemoStock(String size, String colour, int quantity) {}

  record DemoPhoto(String file, String colour, String alt) {}

  @Override
  public boolean noProductsYet() {
    return productRepository.count() == 0;
  }

  @Override
  public Map<UUID, Integer> create() {
    Map<UUID, Integer> stock = new LinkedHashMap<>();
    for (DemoProduct demo : jsonMapper.readValue(file("products.json"), DemoProduct[].class)) {
      if (!productRepository.existsByName(demo.name())) {
        stock.putAll(create(demo));
      }
    }
    return stock;
  }

  private Map<UUID, Integer> create(DemoProduct demo) {
    ProductForm created = productAdminService.create(new ProductForm(
        null, null, null, null, demo.name(), demo.description(), demo.keywords(), Money.rupees(demo.mrpRupees()),
        demo.discountPercent(), null, demo.featured(), "India",
        "HappyBag (placeholder name and address of the manufacturer)", demo.netQuantity(),
        demo.sizes().stream().map(v -> new ProductForm.Option(null, v)).toList(),
        demo.colours().stream().map(v -> new ProductForm.Option(null, v)).toList(),
        demo.stock().stream().map(s -> new ProductForm.Variant(null, s.size(), s.colour(), null, true)).toList(),
        null), SYSTEM);

    List<PhotoLine> lines = new ArrayList<>();
    for (DemoPhoto photo : demo.photos()) {
      UUID colourId = created.colours().stream().filter(c -> c.value().equals(photo.colour()))
          .map(ProductForm.Option::id).findFirst().orElse(null);
      UUID photoId = productPhotoService.add(created.id(), file(photo.file() + ".jpg"), colourId, SYSTEM).getLast().id();
      lines.add(new PhotoLine(photoId, colourId, photo.alt()));
    }
    productPhotoService.arrange(created.id(), lines, SYSTEM);
    productAdminService.publish(created.id(), created.version(), SYSTEM);

    Map<UUID, Integer> stock = new LinkedHashMap<>();
    for (ProductForm.Variant variant : created.variants()) {
      demo.stock().stream()
          .filter(s -> Objects.equals(s.size(), variant.size()) && Objects.equals(s.colour(), variant.colour()))
          .forEach(s -> stock.put(variant.id(), s.quantity()));
    }
    return stock;
  }

  private static byte[] file(String name) {
    try (InputStream in = new ClassPathResource("demo/" + name).getInputStream()) {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}

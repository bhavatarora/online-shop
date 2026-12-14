package com.shop.catalogue.web;

import com.shop.catalogue.ImageProperties;
import com.shop.catalogue.ProductStatus;
import com.shop.catalogue.SearchQuery;
import com.shop.catalogue.domain.ProductAdminService;
import com.shop.catalogue.domain.ProductForm;
import com.shop.catalogue.domain.ProductPhotoService;
import com.shop.shared.CurrentUser;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin: products")
class AdminProductsController {

  private final ProductAdminService productAdminService;
  private final ProductPhotoService productPhotoService;
  private final ImageProperties imageProperties;
  private final JdbcClient jdbcClient;

  AdminProductsController(
      ProductAdminService productAdminService, ProductPhotoService productPhotoService, ImageProperties imageProperties,
      JdbcClient jdbcClient) {
    this.productAdminService = productAdminService;
    this.productPhotoService = productPhotoService;
    this.imageProperties = imageProperties;
    this.jdbcClient = jdbcClient;
  }

  record ProductRow(
      UUID id, String name, @Schema(types = {"object", "null"}) ProductForm.Image image, long pricePaise,
      ProductStatus status, Instant updatedAt) {}

  record PricePreview(long pricePaise) {}

  record ProductVersion(int version) {}

  @GetMapping("/products")
  @Operation(summary = "Products of every status, last changed first; search by words or SKU")
  @Transactional(readOnly = true)
  public Page<ProductRow> products(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) ProductStatus status,
      @RequestParam(required = false) Integer page) {
    PageQuery query = PageQuery.of(page, PageQuery.ADMIN_SIZE);
    List<String> where = new ArrayList<>();
    Map<String, Object> params = new HashMap<>();
    if (status != null) {
      where.add("p.status = cast(:status as catalogue.product_status)");
      params.put("status", status.name());
    }
    String typed = q == null ? "" : q.trim();
    if (!typed.isEmpty()) {
      List<String> words = new ArrayList<>();
      List<String> patterns = SearchQuery.patterns(typed);
      for (int i = 0; i < patterns.size(); i++) {
        words.add("p.search_text like :w" + i);
        params.put("w" + i, patterns.get(i));
      }
      String sku = "exists (select 1 from catalogue.product_variant v where v.product_id = p.id"
          + " and lower(v.sku) like :sku escape '\\')";
      params.put("sku", "%" + typed.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
          .replace("_", "\\_") + "%");
      where.add("(" + (words.isEmpty() ? "false" : String.join(" and ", words)) + " or " + sku + ")");
    }
    String filter = where.isEmpty() ? "" : " where " + String.join(" and ", where);
    long total = jdbcClient.sql("select count(*) from catalogue.product p" + filter).params(params)
        .query(Long.class).single();
    List<ProductRow> rows = jdbcClient.sql("""
            select p.id, p.name, p.price_paise, cast(p.status as text) as status, p.updated_at,
                   i.id as image_id, i.storage_key, i.alt_text, i.width, i.height, i.colour_id
            from catalogue.product p
            left join lateral (select * from catalogue.product_image where product_id = p.id
                               order by sort_order, id limit 1) i on true""" + filter + " order by p.updated_at desc, p.id desc limit :limit offset :offset")
        .params(params).param("limit", query.size()).param("offset", query.offset())
        .query((rs, i) -> new ProductRow(rs.getObject("id", UUID.class), rs.getString("name"), image(rs),
            rs.getLong("price_paise"), ProductStatus.valueOf(rs.getString("status")),
            rs.getTimestamp("updated_at").toInstant()))
        .list();
    return Page.of(rows, query, total);
  }

  private ProductForm.Image image(ResultSet rs) throws SQLException {
    UUID id = rs.getObject("image_id", UUID.class);
    return id == null ? null : new ProductForm.Image(id, imageProperties.url(rs.getString("storage_key")),
        rs.getString("alt_text"), rs.getInt("width"), rs.getInt("height"), rs.getObject("colour_id", UUID.class));
  }

  @PostMapping("/products")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create a product (as a draft)")
  public ProductForm create(@RequestBody ProductForm form) {
    return productAdminService.create(form, CurrentUser.require().userId());
  }

  @GetMapping("/products/{id}")
  @Operation(summary = "One product as the form shows it")
  public ProductForm product(@PathVariable UUID id) {
    return productAdminService.get(id);
  }

  @PutMapping("/products/{id}")
  @Operation(summary = "Save the whole product form; an old version is 409 VERSION_CONFLICT")
  public ProductForm update(@PathVariable UUID id, @RequestBody ProductForm form) {
    return productAdminService.update(id, form, CurrentUser.require().userId());
  }

  @PostMapping("/products/{id}/publish")
  @Operation(summary = "Show a draft or archived product in the shop; 409 PRODUCT_NOT_READY without a variant on sale or a photo")
  public ProductForm publish(@PathVariable UUID id, @RequestBody ProductVersion body) {
    return productAdminService.publish(id, body.version(), CurrentUser.require().userId());
  }

  @PostMapping("/products/{id}/archive")
  @Operation(summary = "Take a published product out of the shop")
  public ProductForm archive(@PathVariable UUID id, @RequestBody ProductVersion body) {
    return productAdminService.archive(id, body.version(), CurrentUser.require().userId());
  }

  @PostMapping(path = "/products/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(summary = "Add a photo (JPEG or PNG, at most 10 MB and 40 megapixels); returns all photos of the product")
  public List<ProductForm.Image> addPhoto(
      @PathVariable UUID id, @RequestPart MultipartFile file, @RequestParam(required = false) UUID colourId)
      throws IOException {
    return productPhotoService.add(id, file.getBytes(), colourId, CurrentUser.require().userId());
  }

  @PutMapping("/products/{id}/images")
  @Operation(summary = "Order, colour and description of all photos; returns them")
  public List<ProductForm.Image> arrangePhotos(
      @PathVariable UUID id, @RequestBody List<ProductPhotoService.PhotoLine> photos) {
    return productPhotoService.arrange(id, photos, CurrentUser.require().userId());
  }

  @DeleteMapping("/products/{id}/images/{imageId}")
  @Operation(summary = "Delete a photo; the last one of a published product is 409 LAST_IMAGE. Returns the others")
  public List<ProductForm.Image> deletePhoto(@PathVariable UUID id, @PathVariable UUID imageId) {
    return productPhotoService.delete(id, imageId, CurrentUser.require().userId());
  }

  @GetMapping("/price-preview")
  @Operation(summary = "The price for an MRP and a discount, as saving would calculate it")
  public PricePreview pricePreview(@RequestParam long mrpPaise, @RequestParam int discountPercent) {
    return new PricePreview(productAdminService.pricePreview(mrpPaise, discountPercent));
  }
}

package com.shop.views.web;

import com.shop.catalogue.ImageProperties;
import com.shop.catalogue.Photo;
import com.shop.catalogue.SearchQuery;
import com.shop.shared.ApiException;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What visitors see: published products only, and of the stock only how many one customer may buy. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Public")
class PublicProductsController {

  private static final int HOME_SIZE = 12;
  private static final int MAX_EACH = 10;

  private final JdbcClient jdbcClient;
  private final ImageProperties imageProperties;

  PublicProductsController(JdbcClient jdbcClient, ImageProperties imageProperties) {
    this.jdbcClient = jdbcClient;
    this.imageProperties = imageProperties;
  }

  /** Named as they appear in the page address. */
  enum ProductSort {
    newest("p.first_published_at desc, p.id desc"),
    price_asc("p.price_paise, p.id"),
    price_desc("p.price_paise desc, p.id desc");

    private final String orderBy;

    ProductSort(String orderBy) {
      this.orderBy = orderBy;
    }
  }

  record Card(
      String slug, String name, long mrpPaise, int discountPercent, long pricePaise,
      @Schema(types = {"object", "null"}) Photo image, boolean inStock) {}

  record Home(List<Card> featured, List<Card> newest) {}

  record ProductOption(UUID id, String value) {}

  /** {@code maxQuantity} is the smaller of 10 and the available number. */
  record ProductVariant(
      UUID id,
      @Schema(types = {"string", "null"}, format = "uuid") UUID sizeId,
      @Schema(types = {"string", "null"}, format = "uuid") UUID colourId,
      boolean inStock, int maxQuantity) {}

  record ProductPhoto(
      String baseUrl, String alt, int width, int height,
      @Schema(types = {"string", "null"}, format = "uuid") UUID colourId) {}

  record Product(
      UUID id, String slug, String name, String description, long mrpPaise, int discountPercent, long pricePaise,
      @Schema(types = {"string", "null"}) String countryOfOrigin,
      @Schema(types = {"string", "null"}) String manufacturerDetails,
      @Schema(types = {"string", "null"}) String netQuantity,
      List<ProductOption> sizes, List<ProductOption> colours, List<ProductVariant> variants, List<ProductPhoto> images) {}

  private static final String IN_STOCK = """
      exists (select 1 from catalogue.product_variant v join inventory.stock_level s on s.variant_id = v.id
              where v.product_id = p.id and v.active and s.on_hand > s.reserved)""";

  private static final String CARDS = """
      select p.slug, p.name, p.mrp_paise, p.discount_percent, p.price_paise, i.storage_key, i.alt_text, i.width, i.height,
             %s as in_stock
      from catalogue.product p
      left join lateral (select * from catalogue.product_image where product_id = p.id
                         order by sort_order, id limit 1) i on true
      where p.status = 'PUBLISHED'
      """.formatted(IN_STOCK);

  record ProductUrl(String slug, Instant updatedAt) {}

  private static final int URLS_PER_PAGE = 1000;

  /** Every published product, oldest first so the pages stay the same as products are added. */
  @GetMapping("/product-urls")
  @Operation(summary = "The addresses of all published products, 1,000 per page, for the sitemap")
  @Transactional(readOnly = true)
  public Page<ProductUrl> productUrls(@RequestParam(required = false) Integer page) {
    PageQuery query = PageQuery.of(page, URLS_PER_PAGE);
    long total = jdbcClient.sql("select count(*) from catalogue.product where status = 'PUBLISHED'")
        .query(Long.class).single();
    List<ProductUrl> urls = jdbcClient.sql("""
            select slug, updated_at from catalogue.product where status = 'PUBLISHED'
            order by first_published_at, id limit :limit offset :offset""")
        .param("limit", query.size()).param("offset", query.offset())
        .query((rs, i) -> new ProductUrl(rs.getString("slug"), rs.getTimestamp("updated_at").toInstant())).list();
    return Page.of(urls, query, total);
  }

  @GetMapping("/home")
  @Operation(summary = "Featured products by their position, and the newest ones; at most 12 each")
  @Transactional(readOnly = true)
  public Home home() {
    return new Home(
        jdbcClient.sql(CARDS + " and p.featured_rank is not null order by p.featured_rank, p.id limit :limit")
            .param("limit", HOME_SIZE).query(this::card).list(),
        jdbcClient.sql(CARDS + " order by " + ProductSort.newest.orderBy + " limit :limit")
            .param("limit", HOME_SIZE).query(this::card).list());
  }

  @GetMapping("/products")
  @Operation(summary = "Published products; every searched word must appear in the name, keywords or colours")
  @Transactional(readOnly = true)
  public Page<Card> products(
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "newest") ProductSort sort,
      @RequestParam(defaultValue = "false") boolean inStock,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer size) {
    PageQuery query = PageQuery.of(page, size, PageQuery.PUBLIC_SIZE, PageQuery.PUBLIC_MAX);
    StringBuilder filter = new StringBuilder();
    Map<String, Object> params = new HashMap<>();
    for (String pattern : SearchQuery.patterns(q)) {
      String name = "w" + params.size();
      filter.append(" and p.search_text like :").append(name);
      params.put(name, pattern);
    }
    if (inStock) {
      filter.append(" and ").append(IN_STOCK);
    }
    long total = jdbcClient.sql("select count(*) from catalogue.product p where p.status = 'PUBLISHED'" + filter)
        .params(params).query(Long.class).single();
    List<Card> cards = jdbcClient.sql(CARDS + filter + " order by " + sort.orderBy + " limit :limit offset :offset")
        .params(params).param("limit", query.size()).param("offset", query.offset()).query(this::card).list();
    return Page.of(cards, query, total);
  }

  @GetMapping("/products/{slug}")
  @Operation(summary = "One published product with the sizes, colours and variants on sale")
  @Transactional(readOnly = true)
  public Product product(@PathVariable String slug) {
    Product p = jdbcClient.sql("select * from catalogue.product where slug = :slug and status = 'PUBLISHED'")
        .param("slug", slug)
        .query((rs, i) -> new Product(rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("name"),
            rs.getString("description"), rs.getLong("mrp_paise"), rs.getInt("discount_percent"), rs.getLong("price_paise"),
            rs.getString("country_of_origin"), rs.getString("manufacturer_details"), rs.getString("net_quantity"),
            List.of(), List.of(), List.of(), List.of()))
        .optional().orElseThrow(ApiException::notFound);
    List<ProductVariant> variants = jdbcClient.sql("""
            select v.id, v.size_id, v.colour_id, least(:maxEach, greatest(0, coalesce(s.on_hand - s.reserved, 0))) as max_quantity
            from catalogue.product_variant v left join inventory.stock_level s on s.variant_id = v.id
            where v.product_id = :id and v.active order by v.id""")
        .param("id", p.id()).param("maxEach", MAX_EACH)
        .query((rs, i) -> new ProductVariant(rs.getObject("id", UUID.class), rs.getObject("size_id", UUID.class),
            rs.getObject("colour_id", UUID.class), rs.getInt("max_quantity") > 0, rs.getInt("max_quantity")))
        .list();
    List<ProductPhoto> photos = jdbcClient.sql("""
            select storage_key, alt_text, width, height, colour_id from catalogue.product_image
            where product_id = :id order by sort_order, id""")
        .param("id", p.id())
        .query((rs, i) -> new ProductPhoto(imageProperties.url(rs.getString("storage_key")), rs.getString("alt_text"),
            rs.getInt("width"), rs.getInt("height"), rs.getObject("colour_id", UUID.class)))
        .list();
    return new Product(p.id(), p.slug(), p.name(), p.description(), p.mrpPaise(), p.discountPercent(), p.pricePaise(),
        p.countryOfOrigin(), p.manufacturerDetails(), p.netQuantity(), options(p.id(), "SIZE"), options(p.id(), "COLOUR"),
        variants, photos);
  }

  /** A size or colour of which nothing is on sale is not offered. */
  private List<ProductOption> options(UUID productId, String kind) {
    return jdbcClient.sql("""
            select o.id, o.value from catalogue.product_option o
            where o.product_id = :id and o.kind = cast(:kind as catalogue.option_kind)
              and exists (select 1 from catalogue.product_variant v
                          where v.product_id = o.product_id and v.active and o.id in (v.size_id, v.colour_id))
            order by o.sort_order, o.id""")
        .param("id", productId).param("kind", kind)
        .query((rs, i) -> new ProductOption(rs.getObject("id", UUID.class), rs.getString("value"))).list();
  }

  private Card card(ResultSet rs, int row) throws SQLException {
    String storageKey = rs.getString("storage_key");
    Photo photo = storageKey == null ? null : new Photo(imageProperties.url(storageKey), rs.getString("alt_text"),
        rs.getInt("width"), rs.getInt("height"));
    return new Card(rs.getString("slug"), rs.getString("name"), rs.getLong("mrp_paise"), rs.getInt("discount_percent"),
        rs.getLong("price_paise"), photo, rs.getBoolean("in_stock"));
  }
}

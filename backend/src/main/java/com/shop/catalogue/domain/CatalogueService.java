package com.shop.catalogue.domain;

import com.shop.catalogue.CatalogueApi;
import com.shop.catalogue.ImageProperties;
import com.shop.catalogue.Photo;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CatalogueService implements CatalogueApi {

  private final JdbcClient jdbcClient;
  private final ImageProperties imageProperties;

  CatalogueService(JdbcClient jdbcClient, ImageProperties imageProperties) {
    this.jdbcClient = jdbcClient;
    this.imageProperties = imageProperties;
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, Item> items(Collection<UUID> variantIds) {
    Map<UUID, Item> items = new HashMap<>();
    if (variantIds.isEmpty()) {
      return items;
    }
    jdbcClient.sql("""
            select v.id, p.id as product_id, p.slug, p.name, size.value as size, colour.value as colour, v.sku,
                   p.mrp_paise, p.price_paise, v.active and p.status = 'PUBLISHED' as sold,
                   i.storage_key, i.alt_text, i.width, i.height
            from catalogue.product_variant v
            join catalogue.product p on p.id = v.product_id
            left join catalogue.product_option size on size.id = v.size_id
            left join catalogue.product_option colour on colour.id = v.colour_id
            left join lateral (
              select * from catalogue.product_image where product_id = p.id
              order by case when colour_id = v.colour_id then 0 when colour_id is null then 1 else 2 end, sort_order, id
              limit 1) i on true
            where v.id in (:ids)""")
        .param("ids", Set.copyOf(variantIds))
        .query(rs -> {
          String key = rs.getString("storage_key");
          Photo photo = key == null ? null : new Photo(imageProperties.url(key), rs.getString("alt_text"),
              rs.getInt("width"), rs.getInt("height"));
          UUID id = rs.getObject("id", UUID.class);
          items.put(id, new Item(id, rs.getObject("product_id", UUID.class), rs.getString("slug"), rs.getString("name"),
              rs.getString("size"), rs.getString("colour"), rs.getString("sku"), photo, rs.getLong("mrp_paise"), rs.getLong("price_paise"),
              rs.getBoolean("sold")));
        });
    return items;
  }
}

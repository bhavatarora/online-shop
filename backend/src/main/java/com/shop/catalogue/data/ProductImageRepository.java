package com.shop.catalogue.data;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductImageRepository extends JpaRepository<ProductImageEntity, UUID> {

  @Query("select i from ProductImageEntity i where i.productId = :productId order by i.sortOrder, i.id")
  List<ProductImageEntity> ofProduct(UUID productId);

  long countByProductId(UUID productId);
}

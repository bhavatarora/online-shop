package com.shop.catalogue.data;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductVariantRepository extends JpaRepository<ProductVariantEntity, UUID> {

  @Query("select v from ProductVariantEntity v where v.productId = :productId order by v.id")
  List<ProductVariantEntity> ofProduct(UUID productId);
}

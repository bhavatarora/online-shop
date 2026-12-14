package com.shop.catalogue.data;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductOptionRepository extends JpaRepository<ProductOptionEntity, UUID> {

  @Query("select o from ProductOptionEntity o where o.productId = :productId order by o.kind, o.sortOrder, o.id")
  List<ProductOptionEntity> ofProduct(UUID productId);
}

package com.shop.catalogue.data;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {

  /** Locks the product row; saves of one product happen one at a time. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from ProductEntity p where p.id = :id")
  Optional<ProductEntity> lock(UUID id);

  @Query(value = "select exists (select 1 from catalogue.product where slug = :slug and id <> :id)", nativeQuery = true)
  boolean slugTaken(String slug, UUID id);
}

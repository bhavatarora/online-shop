package com.shop.catalogue.data;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {

  boolean existsByName(String name);

  /** Locks the product row; saves of one product happen one at a time. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from ProductEntity p where p.id = :id")
  Optional<ProductEntity> lock(UUID id);

  @Query(value = "select exists (select 1 from catalogue.product where slug = :slug and id <> :id)", nativeQuery = true)
  boolean slugTaken(String slug, UUID id);

  /** Plain SQL, so the version stays the same. */
  @Modifying
  @Query(value = "update catalogue.product set updated_at = :now, updated_by = :adminId where id = :id", nativeQuery = true)
  void photosChanged(UUID id, UUID adminId, Instant now);

  @Modifying(clearAutomatically = true)
  @Query(value = """
      update catalogue.product
      set status = 'PUBLISHED', first_published_at = coalesce(first_published_at, :now), version = version + 1,
          updated_at = :now, updated_by = :adminId
      where id = :id and status in ('DRAFT', 'ARCHIVED')""", nativeQuery = true)
  int publish(UUID id, UUID adminId, Instant now);

  @Modifying(clearAutomatically = true)
  @Query(value = """
      update catalogue.product
      set status = 'ARCHIVED', version = version + 1, updated_at = :now, updated_by = :adminId
      where id = :id and status = 'PUBLISHED'""", nativeQuery = true)
  int archive(UUID id, UUID adminId, Instant now);
}

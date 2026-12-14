package com.shop.identity.data;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoginMethodRepository extends JpaRepository<LoginMethodEntity, UUID> {

  Optional<LoginMethodEntity> findByProviderAndProviderSubject(LoginMethodEntity.Provider provider, String subject);
}

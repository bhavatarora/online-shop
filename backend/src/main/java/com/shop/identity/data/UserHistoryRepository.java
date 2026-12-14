package com.shop.identity.data;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserHistoryRepository extends JpaRepository<UserHistoryEntity, UUID> {}

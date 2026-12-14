package com.shop.settings.data;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SettingRepository extends JpaRepository<SettingEntity, String> {

  /** Locks the rows about to change, in key order, so two admins saving together cannot lose a change. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from SettingEntity s where s.key in :keys order by s.key")
  List<SettingEntity> lockAll(Collection<String> keys);
}

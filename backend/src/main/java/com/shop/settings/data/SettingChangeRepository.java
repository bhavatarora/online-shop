package com.shop.settings.data;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SettingChangeRepository extends JpaRepository<SettingChangeEntity, UUID> {

  /** Newest first; IDs are UUID version 7, so the ID orders by time and keeps the order stable. */
  @Query(value = "select * from settings.setting_change order by id desc limit :limit offset :offset", nativeQuery = true)
  List<SettingChangeEntity> page(int limit, long offset);
}

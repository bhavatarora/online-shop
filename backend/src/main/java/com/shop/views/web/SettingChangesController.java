package com.shop.views.web;

import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Admin: settings")
class SettingChangesController {

  private final JdbcClient jdbcClient;

  SettingChangesController(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  record SettingChange(
      Instant at, String key,
      @Schema(types = {"string", "null"}) String oldValue,
      @Schema(types = {"string", "null"}) String newValue,
      String actorName) {}

  @GetMapping("/api/v1/admin/settings/changes")
  @Operation(summary = "Who changed which setting or PIN code, newest first")
  @Transactional(readOnly = true)
  public Page<SettingChange> changes(@RequestParam(required = false) Integer page) {
    PageQuery query = PageQuery.of(page, PageQuery.ADMIN_SIZE);
    long total = jdbcClient.sql("select count(*) from settings.setting_change").query(Long.class).single();
    List<SettingChange> items = jdbcClient.sql("""
            select c.created_at, c.key, c.old_value, c.new_value,
                   coalesce(actor.name, actor.contact_email, 'System') as actor_name
            from settings.setting_change c
            left join identity.app_user actor_user on actor_user.id = c.actor_id
            left join customer.account actor on actor.id = actor_user.account_id
            order by c.id desc limit :limit offset :offset""")
        .param("limit", query.size()).param("offset", query.offset())
        .query((rs, i) -> new SettingChange(rs.getTimestamp("created_at").toInstant(), rs.getString("key"),
            rs.getString("old_value"), rs.getString("new_value"), rs.getString("actor_name")))
        .list();
    return Page.of(items, query, total);
  }
}

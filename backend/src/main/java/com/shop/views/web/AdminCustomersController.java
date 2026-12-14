package com.shop.views.web;

import com.shop.identity.UserAdminApi;
import com.shop.shared.ApiException;
import com.shop.shared.CurrentUser;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin: the customer list, details with the block history, and block and unblock. */
@RestController
@RequestMapping("/api/v1/admin/customers")
@Tag(name = "Admin: customers")
class AdminCustomersController {

  private final JdbcClient jdbcClient;
  private final UserAdminApi userAdminApi;

  AdminCustomersController(JdbcClient jdbcClient, UserAdminApi userAdminApi) {
    this.jdbcClient = jdbcClient;
    this.userAdminApi = userAdminApi;
  }

  enum Source { WEBSITE, ADMIN }

  enum UserStatus { ACTIVE, BLOCKED, DELETED }

  enum UserAction { BLOCKED, UNBLOCKED, ROLE_CHANGED, DELETED }

  record CustomerRow(
      UUID accountId,
      @Schema(types = {"string", "null"}) String name,
      @Schema(types = {"string", "null"}) String phone,
      @Schema(types = {"string", "null"}) String email,
      Source source,
      /** Empty for customers who never logged in, such as phone orders. */
      @Schema(types = {"string", "null"}) UserStatus userStatus,
      long orderCount) {}

  record HistoryEntry(Instant at, UserAction action, @Schema(types = {"string", "null"}) String reason, String actorName) {}

  record CustomerDetail(
      UUID accountId,
      @Schema(types = {"string", "null"}) String name,
      @Schema(types = {"string", "null"}) String phone,
      @Schema(types = {"string", "null"}) String email,
      Source source,
      @Schema(types = {"string", "null"}) UserStatus userStatus,
      long orderCount,
      Instant createdAt,
      List<HistoryEntry> userHistory) {}

  record ReasonForm(String reason) {}

  private static final String SELECT = """
      select a.id, a.name, a.phone, a.contact_email, cast(a.source as text) as source,
             cast(u.status as text) as user_status,
             (select count(*) from orders.customer_order o where o.account_id = a.id) as order_count,
             a.created_at
      from customer.account a left join identity.app_user u on u.account_id = a.id
      """;

  /** Name, phone or email contains the search; LIKE wildcards in it are taken literally. */
  private static final String SEARCH = """
      where (:q = '' or lower(coalesce(a.name, '')) like :like escape '\\'
             or lower(coalesce(a.contact_email, '')) like :like escape '\\'
             or (:digits <> '' and coalesce(a.phone, '') like :phoneLike escape '\\'))
      """;

  private static String likeOf(String text) {
    return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }

  @GetMapping
  @Operation(summary = "Customers, newest first; search in name, phone and email")
  @Transactional(readOnly = true)
  public Page<CustomerRow> customers(
      @RequestParam(required = false) String q, @RequestParam(required = false) Integer page) {
    PageQuery query = PageQuery.of(page, PageQuery.ADMIN_SIZE);
    String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
    String digits = search.replaceAll("\\D", "");
    if (digits.length() > 10) {
      digits = digits.substring(digits.length() - 10); // +91 98765 43210 finds the stored +919876543210
    }
    var params = new java.util.HashMap<String, Object>();
    params.put("q", search);
    params.put("like", likeOf(search));
    params.put("digits", digits.length() >= 3 ? digits : "");
    params.put("phoneLike", likeOf(digits));
    long total = jdbcClient.sql("select count(*) from customer.account a " + SEARCH).params(params)
        .query(Long.class).single();
    List<CustomerRow> rows = jdbcClient.sql(SELECT + SEARCH + " order by a.id desc limit :limit offset :offset")
        .params(params).param("limit", query.size()).param("offset", query.offset())
        .query((rs, i) -> new CustomerRow(
            rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("phone"), rs.getString("contact_email"),
            Source.valueOf(rs.getString("source")), status(rs.getString("user_status")), rs.getLong("order_count")))
        .list();
    return Page.of(rows, query, total);
  }

  @GetMapping("/{accountId}")
  @Operation(summary = "One customer with the history of blocks, unblocks and role changes")
  @Transactional(readOnly = true)
  public CustomerDetail customer(@PathVariable UUID accountId) {
    var detail = jdbcClient.sql(SELECT + " where a.id = :id").param("id", accountId)
        .query((rs, i) -> new CustomerDetail(
            rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("phone"), rs.getString("contact_email"),
            Source.valueOf(rs.getString("source")), status(rs.getString("user_status")), rs.getLong("order_count"),
            rs.getTimestamp("created_at").toInstant(), List.of()))
        .optional().orElseThrow(ApiException::notFound);
    List<HistoryEntry> history = jdbcClient.sql("""
            select h.created_at, cast(h.action as text) as action, h.reason,
                   coalesce(actor.name, actor.contact_email, 'System') as actor_name
            from identity.user_history h
            join identity.app_user u on u.id = h.user_id
            left join identity.app_user actor_user on actor_user.id = h.actor_id
            left join customer.account actor on actor.id = actor_user.account_id
            where u.account_id = :id
            order by h.id desc""")
        .param("id", accountId)
        .query((rs, i) -> new HistoryEntry(rs.getTimestamp("created_at").toInstant(),
            UserAction.valueOf(rs.getString("action")), rs.getString("reason"), rs.getString("actor_name")))
        .list();
    return new CustomerDetail(detail.accountId(), detail.name(), detail.phone(), detail.email(), detail.source(),
        detail.userStatus(), detail.orderCount(), detail.createdAt(), history);
  }

  @PostMapping("/{accountId}/block")
  @Operation(summary = "Block a customer with a reason; they are logged out everywhere at once")
  public CustomerDetail block(@PathVariable UUID accountId, @RequestBody ReasonForm form) {
    userAdminApi.block(accountId, form.reason(), CurrentUser.require().userId());
    return customer(accountId);
  }

  @PostMapping("/{accountId}/unblock")
  @Operation(summary = "Unblock a customer with a reason")
  public CustomerDetail unblock(@PathVariable UUID accountId, @RequestBody ReasonForm form) {
    userAdminApi.unblock(accountId, form.reason(), CurrentUser.require().userId());
    return customer(accountId);
  }

  private static UserStatus status(String value) {
    return value == null ? null : UserStatus.valueOf(value);
  }
}

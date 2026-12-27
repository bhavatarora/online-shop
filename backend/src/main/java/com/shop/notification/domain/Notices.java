package com.shop.notification.domain;

import com.shop.notification.NotificationType;
import com.shop.shared.ApiException;
import com.shop.shared.Ids;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import com.shop.shared.TenantContext;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The notices of the bell. A customer reaches only notices with their own account ID in the SQL; the admins share one
 * list, so read by one admin means read by all.
 */
@Service
public class Notices {

  /** The channel of PostgreSQL NOTIFY; the message is the account ID, or {@value #ADMIN} for the admins. */
  static final String CHANNEL = "shop_notices";
  static final String ADMIN = "ADMIN";

  private final JdbcClient jdbcClient;

  Notices(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  public record Notice(
      UUID id, NotificationType type, String title, String body, String link, Instant createdAt, boolean read) {}

  public record NoticePage(
      List<Notice> items, int page, int size, long totalItems, int totalPages, long unreadCount) {}

  /** {@code orderId} can be null; {@code accountId} is null for the admins. */
  record NewNotice(
      String eventKey, UUID accountId, UUID orderId, NoticeTexts.Text text, String link,
      String emailTo, String emailContent) {}

  /**
   * Saves the notice and its email, once per event key, and tells the open browsers of its reader once the transaction
   * commits (that is when PostgreSQL delivers NOTIFY). False if it existed already.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  boolean add(NewNotice n) {
    UUID id = jdbcClient.sql("""
            insert into notification.notification (id, audience, account_id, order_id, type, title, body, link, event_key)
            values (:id, cast(:audience as notification.notification_audience), cast(:accountId as uuid),
              cast(:orderId as uuid), cast(:type as notification.notification_type), :title, :body, :link, :eventKey)
            on conflict (tenant_id, event_key) do nothing
            returning id""")
        .param("id", Ids.newId()).param("audience", n.accountId() == null ? "ADMIN" : "CUSTOMER")
        .param("accountId", text(n.accountId())).param("orderId", text(n.orderId())).param("type", n.text().type().name())
        .param("title", n.text().title()).param("body", n.text().body()).param("link", n.link())
        .param("eventKey", n.eventKey())
        .query(UUID.class).optional().orElse(null);
    if (id == null) {
      return false;
    }
    if (n.emailTo() != null) {
      jdbcClient.sql("""
              insert into notification.message_delivery (id, notification_id, channel, recipient, content, status, next_attempt_at)
              values (:id, :notificationId, 'EMAIL', :recipient, :content, 'PENDING', now())""")
          .param("id", Ids.newId()).param("notificationId", id).param("recipient", n.emailTo())
          .param("content", n.emailContent()).update();
    }
    jdbcClient.sql("select pg_notify(:channel, :reader)").param("channel", CHANNEL)
        .param("reader", LiveUpdates.key(TenantContext.requireId(),
            n.accountId() == null ? ADMIN : n.accountId().toString()))
        .query((rs, i) -> 1).list();
    return true;
  }

  /** Newest first; the account's own, or the admins' with a null account. */
  @Transactional(readOnly = true)
  public NoticePage page(UUID accountId, PageQuery query) {
    String whose = whose(accountId);
    long total = jdbcClient.sql("select count(*) from notification.notification where " + whose)
        .param("accountId", accountId).query(Long.class).single();
    long unread = jdbcClient.sql("select count(*) from notification.notification where read_at is null and " + whose)
        .param("accountId", accountId).query(Long.class).single();
    List<Notice> items = jdbcClient.sql("select * from notification.notification where " + whose
            + " order by id desc limit :limit offset :offset")
        .param("accountId", accountId).param("limit", query.size()).param("offset", query.offset())
        .query((rs, i) -> new Notice(rs.getObject("id", UUID.class), NotificationType.valueOf(rs.getString("type")),
            rs.getString("title"), rs.getString("body"), rs.getString("link"), rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("read_at") != null))
        .list();
    Page<Notice> page = Page.of(items, query, total);
    return new NoticePage(page.items(), page.page(), page.size(), page.totalItems(), page.totalPages(), unread);
  }

  /** Another customer's notice is answered like one that does not exist. */
  @Transactional
  public void read(UUID accountId, UUID noticeId) {
    boolean found = jdbcClient.sql("select exists (select 1 from notification.notification where id = :id and "
            + whose(accountId) + ")")
        .param("id", noticeId).param("accountId", accountId).query(Boolean.class).single();
    if (!found) {
      throw ApiException.notFound();
    }
    jdbcClient.sql("update notification.notification set read_at = now(), updated_at = now() where id = :id and read_at is null")
        .param("id", noticeId).update();
  }

  @Transactional
  public void readAll(UUID accountId) {
    jdbcClient.sql("update notification.notification set read_at = now(), updated_at = now() where read_at is null and "
            + whose(accountId))
        .param("accountId", accountId).update();
  }

  /** The SQL that limits to the reader: the account's own notices, or the admins'. */
  private static String whose(UUID accountId) {
    return accountId == null ? "audience = 'ADMIN' and (cast(:accountId as uuid) is null)" : "account_id = :accountId";
  }

  private static String text(UUID id) {
    return Optional.ofNullable(id).map(UUID::toString).orElse(null);
  }
}

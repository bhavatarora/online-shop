package com.shop.notification.domain;

import com.shop.notification.NotificationSettings;
import com.shop.settings.SettingsApi;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends the emails of notices. Each is taken in its own short transaction and sent outside any transaction, so a slow
 * mail server holds no database connection; a copy that is sending reserves it for a while, so another copy of the
 * application leaves it alone.
 */
@Service
public class Emails {

  private static final Logger log = LoggerFactory.getLogger(Emails.class);

  /** After the 1st, 2nd, ... failure; after the 6th attempt the email is FAILED and an admin can try it again. */
  private static final List<Duration> WAITS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
      Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(12));
  private static final Duration RESERVED_FOR = Duration.ofMinutes(5);

  private final JdbcClient jdbcClient;
  private final ObjectProvider<JavaMailSender> javaMailSender;
  private final SettingsApi settingsApi;
  private final TenantDirectory tenantDirectory;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;

  Emails(
      JdbcClient jdbcClient, ObjectProvider<JavaMailSender> javaMailSender, SettingsApi settingsApi,
      TenantDirectory tenantDirectory, TransactionTemplate transactionTemplate, Clock clock) {
    this.jdbcClient = jdbcClient;
    this.javaMailSender = javaMailSender;
    this.settingsApi = settingsApi;
    this.tenantDirectory = tenantDirectory;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
  }

  private record Due(UUID id, String recipient, String subject, String content, int attempts) {}

  @Scheduled(fixedDelayString = "${shop.jobs.send-emails}", initialDelayString = "${shop.jobs.send-emails}")
  public void sendDue() {
    JavaMailSender sender = javaMailSender.getIfAvailable();
    if (sender == null) {
      return; // no mail server configured: the emails wait until there is one
    }
    // A failure ends this run: when the mail server is down, every email would wait for the time limit in turn; the
    // others are tried in the next run.
    for (TenantInfo tenant : tenantDirectory.active()) {
      boolean completed = Boolean.TRUE.equals(TenantContext.call(tenant, () -> sendDueForTenant(sender)));
      if (!completed) {
        return;
      }
    }
  }

  private boolean sendDueForTenant(JavaMailSender sender) {
    for (Due due = take(); due != null; due = take()) {
      if (!send(sender, due)) {
        return false;
      }
    }
    return true;
  }

  /** The next email that is due, reserved for this copy; null if there is none. */
  private Due take() {
    return transactionTemplate.execute(tx -> jdbcClient.sql("""
            select m.id, m.recipient, m.content, m.attempts, n.title from notification.message_delivery m
            join notification.notification n on n.id = m.notification_id
            where m.status = 'PENDING' and m.next_attempt_at <= :now
            order by m.next_attempt_at limit 1 for update of m skip locked""")
        .param("now", clock.instant().atOffset(ZoneOffset.UTC))
        .query((rs, i) -> new Due(rs.getObject("id", UUID.class), rs.getString("recipient"),
            rs.getString("title") + " · " + settingsApi.text(NotificationSettings.SHOP_NAME), rs.getString("content"),
            rs.getInt("attempts")))
        .optional()
        .map(d -> {
          jdbcClient.sql("update notification.message_delivery set next_attempt_at = :until, updated_at = now() where id = :id")
              .param("until", clock.instant().plus(RESERVED_FOR).atOffset(ZoneOffset.UTC)).param("id", d.id()).update();
          return d;
        })
        .orElse(null));
  }

  /**
   * True if the mail server took the email. Only the sending is inside the try: an email that was sent is never
   * counted as failed, so a problem with saving the result cannot send it a second time. Both results change only an
   * email that is still PENDING, so a change made meanwhile is never overwritten.
   */
  private boolean send(JavaMailSender sender, Due due) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(settingsApi.text(NotificationSettings.SHOP_EMAIL));
    message.setTo(due.recipient());
    message.setSubject(due.subject());
    message.setText(due.content());
    try {
      sender.send(message);
    } catch (RuntimeException e) {
      int attempts = due.attempts() + 1;
      // Only the kind of failure is kept; the message of a mail server may repeat the address.
      String reason = e.getClass().getSimpleName();
      log.warn("Email {} could not be sent (attempt {}): {}", due.id(), attempts, reason);
      boolean giveUp = attempts > WAITS.size();
      jdbcClient.sql("""
              update notification.message_delivery
              set attempts = :attempts, last_error = :reason, status = cast(:status as notification.message_status),
                  next_attempt_at = cast(:next as timestamptz), updated_at = now()
              where id = :id and status = 'PENDING'""")
          .param("attempts", attempts).param("reason", reason).param("status", giveUp ? "FAILED" : "PENDING")
          .param("next", giveUp ? null : clock.instant().plus(WAITS.get(attempts - 1)).toString()).param("id", due.id())
          .update();
      return false;
    }
    jdbcClient.sql("""
            update notification.message_delivery
            set status = 'SENT', attempts = attempts + 1, sent_at = :now, next_attempt_at = null, last_error = null,
                updated_at = now()
            where id = :id and status = 'PENDING'""")
        .param("now", clock.instant().atOffset(ZoneOffset.UTC)).param("id", due.id()).update();
    return true;
  }

  /** A FAILED email is tried again from the start. */
  @Transactional
  public void retry(UUID messageId) {
    int changed = jdbcClient.sql("""
            update notification.message_delivery
            set status = 'PENDING', attempts = 0, next_attempt_at = now(), last_error = null, updated_at = now()
            where id = :id and status = 'FAILED'""")
        .param("id", messageId).update();
    if (changed == 0) {
      boolean exists = jdbcClient.sql("select exists (select 1 from notification.message_delivery where id = :id)")
          .param("id", messageId).query(Boolean.class).single();
      throw exists ? new ApiException(ErrorCode.STATUS_CHANGED) : ApiException.notFound();
    }
  }
}

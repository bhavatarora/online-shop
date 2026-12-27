package com.shop.notification.domain;

import com.shop.catalogue.CatalogueApi;
import com.shop.customer.CustomerApi;
import com.shop.customer.CustomerApi.AccountSummary;
import com.shop.inventory.InventoryApi;
import com.shop.inventory.VariantBackInStock;
import com.shop.notification.NotificationSettings;
import com.shop.notification.domain.NoticeTexts.Text;
import com.shop.settings.SettingsApi;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.Ids;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * "Notify me" for sold-out items. When an item comes back, the customers waiting are told after a short wait, if it is
 * still there then, so stock that is put back by a cancelled order and taken again at once tells nobody.
 */
@Service
public class StockAlerts {

  private final JdbcClient jdbcClient;
  private final CatalogueApi catalogueApi;
  private final InventoryApi inventoryApi;
  private final CustomerApi customerApi;
  private final SettingsApi settingsApi;
  private final Notices notices;
  private final EmailParts emailParts;
  private final TenantDirectory tenantDirectory;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;

  StockAlerts(
      JdbcClient jdbcClient, CatalogueApi catalogueApi, InventoryApi inventoryApi, CustomerApi customerApi,
      SettingsApi settingsApi, Notices notices, EmailParts emailParts, TenantDirectory tenantDirectory,
      TransactionTemplate transactionTemplate, Clock clock) {
    this.jdbcClient = jdbcClient;
    this.catalogueApi = catalogueApi;
    this.inventoryApi = inventoryApi;
    this.customerApi = customerApi;
    this.settingsApi = settingsApi;
    this.notices = notices;
    this.emailParts = emailParts;
    this.tenantDirectory = tenantDirectory;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
  }

  /** The items the customer is waiting for. */
  @Transactional(readOnly = true)
  public List<UUID> waitingFor(UUID accountId) {
    return jdbcClient.sql("select variant_id from notification.stock_alert where account_id = :accountId and status = 'WAITING'"
            + " order by id")
        .param("accountId", accountId).query(UUID.class).list();
  }

  /**
   * Only for an item of a published product that is sold out: {@code NOT_FOUND} for an item that is not sold,
   * {@code ITEM_AVAILABLE} for one that can be bought now. Asking twice keeps one alert.
   */
  @Transactional
  public void add(UUID accountId, UUID variantId) {
    CatalogueApi.Item item = catalogueApi.items(List.of(variantId)).get(variantId);
    if (item == null || !item.sold()) {
      throw ApiException.notFound();
    }
    if (inventoryApi.available(List.of(variantId), null).getOrDefault(variantId, 0) > 0) {
      throw new ApiException(ErrorCode.ITEM_AVAILABLE);
    }
    jdbcClient.sql("""
            insert into notification.stock_alert (id, account_id, variant_id, status, expires_at)
            values (:id, :accountId, :variantId, 'WAITING', :expiresAt)
            on conflict (account_id, variant_id) where status = 'WAITING' do nothing""")
        .param("id", Ids.newId()).param("accountId", accountId).param("variantId", variantId)
        .param("expiresAt", clock.instant().plus(Duration.ofDays(settingsApi.number(NotificationSettings.ALERT_EXPIRY_DAYS)))
            .atOffset(ZoneOffset.UTC))
        .update();
  }

  @Transactional
  public void cancel(UUID accountId, UUID variantId) {
    jdbcClient.sql("""
            update notification.stock_alert set status = 'CANCELLED', updated_at = now()
            where account_id = :accountId and variant_id = :variantId and status = 'WAITING'""")
        .param("accountId", accountId).param("variantId", variantId).update();
  }

  /** The item is back: the waiting alerts are checked again after the configured wait. */
  @ApplicationModuleListener
  void on(VariantBackInStock event) {
    tenantDirectory.find(event.tenantId()).ifPresent(tenant -> TenantContext.run(tenant, () -> markCheck(event)));
  }

  private void markCheck(VariantBackInStock event) {
    jdbcClient.sql("""
            update notification.stock_alert set check_after = :after, updated_at = now()
            where variant_id = :variantId and status = 'WAITING' and check_after is null""")
        .param("after", clock.instant().plus(Duration.ofMinutes(settingsApi.number(NotificationSettings.BACK_IN_STOCK_WAIT_MINUTES)))
            .atOffset(ZoneOffset.UTC))
        .param("variantId", event.variantId()).update();
  }

  /** Alerts that waited too long end first, so they are never sent; then the due checks, one item at a time. */
  @Scheduled(fixedDelayString = "${shop.jobs.stock-alerts}", initialDelayString = "${shop.jobs.stock-alerts}")
  public void checkDue() {
    for (TenantInfo tenant : tenantDirectory.active()) {
      TenantContext.run(tenant, this::checkDueForTenant);
    }
  }

  private void checkDueForTenant() {
    transactionTemplate.executeWithoutResult(tx -> jdbcClient.sql("""
            update notification.stock_alert set status = 'EXPIRED', updated_at = now()
            where status = 'WAITING' and expires_at <= :now""")
        .param("now", clock.instant().atOffset(ZoneOffset.UTC)).update());
    List<UUID> due = jdbcClient.sql("""
            select distinct variant_id from notification.stock_alert
            where status = 'WAITING' and check_after <= :now and expires_at > :now""")
        .param("now", clock.instant().atOffset(ZoneOffset.UTC)).query(UUID.class).list();
    due.forEach(variantId -> transactionTemplate.executeWithoutResult(tx -> check(variantId)));
  }

  private void check(UUID variantId) {
    record Alert(UUID id, UUID accountId) {}
    List<Alert> alerts = jdbcClient.sql("""
            select id, account_id from notification.stock_alert
            where variant_id = :variantId and status = 'WAITING' and check_after <= :now and expires_at > :now
            for update skip locked""")
        .param("variantId", variantId).param("now", clock.instant().atOffset(ZoneOffset.UTC))
        .query((rs, i) -> new Alert(rs.getObject("id", UUID.class), rs.getObject("account_id", UUID.class))).list();
    if (alerts.isEmpty()) {
      return;
    }
    boolean available = inventoryApi.available(List.of(variantId), null).getOrDefault(variantId, 0) > 0;
    CatalogueApi.Item item = catalogueApi.items(List.of(variantId)).get(variantId);
    if (!available || item == null || !item.sold()) {
      jdbcClient.sql("""
              update notification.stock_alert set check_after = null, updated_at = now()
              where id in (:ids) and status = 'WAITING'""")
          .param("ids", alerts.stream().map(Alert::id).toList()).update();
      return;
    }
    Text text = NoticeTexts.backInStock(item.name(), NoticeTexts.variant(item.size(), item.colour()));
    String link = "/products/" + item.slug();
    Map<UUID, AccountSummary> accounts = alerts.stream().map(Alert::accountId).distinct()
        .collect(Collectors.toMap(id -> id, id -> customerApi.find(id).orElse(null), (a, b) -> a));
    for (Alert alert : alerts) {
      AccountSummary account = accounts.get(alert.accountId());
      String to = account == null ? null : account.email();
      notices.add(new Notices.NewNotice("alert:" + alert.id() + ":CUSTOMER", alert.accountId(), null, text, link, to,
          to == null ? null : NoticeTexts.email(account.name(), text, List.of(), emailParts.absolute(link),
              emailParts.contact())));
    }
    jdbcClient.sql("""
            update notification.stock_alert set status = 'SENT', check_after = null, updated_at = now()
            where id in (:ids) and status = 'WAITING'""")
        .param("ids", alerts.stream().map(Alert::id).toList()).update();
  }
}

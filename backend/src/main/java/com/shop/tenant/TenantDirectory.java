package com.shop.tenant;

import com.shop.shared.ShopProperties;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Finds the tenant for a website address or tenant ID. */
@Component
public class TenantDirectory {

  private final JdbcClient jdbcClient;
  private final ShopProperties shopProperties;

  TenantDirectory(JdbcClient jdbcClient, ShopProperties shopProperties) {
    this.jdbcClient = jdbcClient;
    this.shopProperties = shopProperties;
  }

  public Optional<TenantInfo> resolve(String host) {
    String hostname = normalizeHost(host);
    if (hostname.isEmpty()) {
      return Optional.empty();
    }
    return jdbcClient.sql("""
            select tenant_id, tenant_name, public_url, hostname, admin_emails, admin_notify_email
            from tenant.resolve_host(:host)""")
        .param("host", hostname)
        .query((rs, i) -> tenant(rs.getObject("tenant_id", UUID.class), rs.getString("tenant_name"),
            rs.getString("public_url"), rs.getString("hostname"), emails(rs.getString("admin_emails")),
            rs.getString("admin_notify_email")))
        .optional();
  }

  public Optional<TenantInfo> find(UUID tenantId) {
    return jdbcClient.sql("""
            select tenant_id, tenant_name, public_url, admin_emails, admin_notify_email
            from tenant.find_tenant(:id)""")
        .param("id", tenantId)
        .query((rs, i) -> tenant(rs.getObject("tenant_id", UUID.class), rs.getString("tenant_name"),
            rs.getString("public_url"), null, emails(rs.getString("admin_emails")),
            rs.getString("admin_notify_email")))
        .optional();
  }

  public List<TenantInfo> active() {
    return jdbcClient.sql("""
            select tenant_id, tenant_name, public_url, admin_emails, admin_notify_email
            from tenant.active_tenants()""")
        .query((rs, i) -> tenant(rs.getObject("tenant_id", UUID.class), rs.getString("tenant_name"),
            rs.getString("public_url"), null, emails(rs.getString("admin_emails")),
            rs.getString("admin_notify_email")))
        .list();
  }

  private TenantInfo tenant(UUID id, String name, String publicUrl, String hostname, List<String> adminEmails,
      String adminNotifyEmail) {
    // The seeded default shop still has the migration's localhost placeholder; follow the deployment's public URL
    // until a platform admin gives the shop an address of its own.
    if (id.equals(TenantContext.DEFAULT_TENANT_ID) && "http://localhost:3000".equals(publicUrl)) {
      publicUrl = shopProperties.publicUrl().toString();
    }
    return new TenantInfo(id, name, publicUrl, hostname, adminEmails, adminNotifyEmail);
  }

  private static List<String> emails(String value) {
    if (value == null || value.isBlank()) {
      return List.of();
    }
    return Arrays.stream(value.split(","))
        .map(email -> email.trim().toLowerCase(Locale.ROOT))
        .filter(email -> !email.isEmpty())
        .distinct()
        .toList();
  }

  /** Website addresses compare without case, a port or the brackets around an IPv6 address. */
  public static String normalizeHost(String host) {
    if (host == null) {
      return "";
    }
    String value = host.trim().toLowerCase(Locale.ROOT);
    if (value.startsWith("[")) {
      int end = value.indexOf(']');
      return end > 0 ? value.substring(1, end) : value;
    }
    int colon = value.lastIndexOf(':');
    if (colon > 0 && value.indexOf(':') == colon) {
      value = value.substring(0, colon);
    }
    while (value.endsWith(".")) {
      value = value.substring(0, value.length() - 1);
    }
    return value;
  }
}

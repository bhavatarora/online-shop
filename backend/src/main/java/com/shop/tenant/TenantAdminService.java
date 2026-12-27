package com.shop.tenant;

import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.Ids;
import io.swagger.v3.oas.annotations.media.Schema;
import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Provisions and updates shops for platform administrators. */
@Service
class TenantAdminService {

  private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

  private final JdbcClient jdbcClient;

  TenantAdminService(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  public record TenantView(
      UUID id, String name, String publicUrl, boolean active, List<String> adminEmails,
      @Schema(types = {"string", "null"}) String adminNotifyEmail, List<String> domains,
      Instant createdAt, Instant updatedAt) {}

  public record CreateTenantRequest(
      String name, String publicUrl, List<String> adminEmails,
      @Schema(types = {"string", "null"}) String adminNotifyEmail, List<String> domains) {}

  public record UpdateTenantRequest(
      String name, String publicUrl, Boolean active, List<String> adminEmails,
      @Schema(types = {"string", "null"}) String adminNotifyEmail, List<String> domains) {}

  private record Clean(String name, String publicUrl, List<String> adminEmails, String adminNotifyEmail,
      List<String> domains) {}

  @Transactional(readOnly = true)
  public List<TenantView> list() {
    Map<UUID, List<String>> domains = new HashMap<>();
    jdbcClient.sql("select tenant_id, hostname from tenant.admin_domains()")
        .query((rs, i) -> Map.entry(rs.getObject("tenant_id", UUID.class), rs.getString("hostname")))
        .list().forEach(entry -> domains.computeIfAbsent(entry.getKey(), id -> new ArrayList<>()).add(entry.getValue()));
    return jdbcClient.sql("""
            select tenant_id, tenant_name, public_url, active, admin_emails, admin_notify_email,
                   created_at, updated_at
            from tenant.admin_tenants()""")
        .query((rs, i) -> new TenantView(
            rs.getObject("tenant_id", UUID.class), rs.getString("tenant_name"), rs.getString("public_url"),
            rs.getBoolean("active"), splitEmails(rs.getString("admin_emails")), rs.getString("admin_notify_email"),
            domains.getOrDefault(rs.getObject("tenant_id", UUID.class), List.of()).stream().sorted().toList(),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("updated_at", OffsetDateTime.class).toInstant()))
        .list();
  }

  @Transactional(readOnly = true)
  public TenantView get(UUID id) {
    return list().stream().filter(tenant -> tenant.id().equals(id)).findFirst()
        .orElseThrow(ApiException::notFound);
  }

  @Transactional
  public TenantView create(CreateTenantRequest request) {
    Clean clean = validate(request.name(), request.publicUrl(), request.adminEmails(), request.adminNotifyEmail(),
        request.domains());
    UUID id = Ids.newId();
    try {
      jdbcClient.sql("""
              select tenant.admin_create_tenant(:id, :name, :publicUrl, :adminEmails, :adminNotifyEmail, :domains)""")
          .param("id", id).param("name", clean.name()).param("publicUrl", clean.publicUrl())
          .param("adminEmails", String.join(",", clean.adminEmails()))
          .param("adminNotifyEmail", clean.adminNotifyEmail())
          .param("domains", String.join(",", clean.domains()))
          .query((rs, i) -> true).single();
    } catch (DataIntegrityViolationException e) {
      throw duplicateDomain(e);
    }
    return get(id);
  }

  @Transactional
  public TenantView update(UUID id, UpdateTenantRequest request) {
    if (request.active() == null) {
      throw ApiException.validation(List.of(new FieldError("active", "Required")));
    }
    Clean clean = validate(request.name(), request.publicUrl(), request.adminEmails(), request.adminNotifyEmail(),
        request.domains());
    boolean updated;
    try {
      updated = jdbcClient.sql("""
              select tenant.admin_update_tenant(:id, :name, :publicUrl, :active, :adminEmails,
                :adminNotifyEmail, :domains)""")
          .param("id", id).param("name", clean.name()).param("publicUrl", clean.publicUrl())
          .param("active", request.active()).param("adminEmails", String.join(",", clean.adminEmails()))
          .param("adminNotifyEmail", clean.adminNotifyEmail())
          .param("domains", String.join(",", clean.domains()))
          .query(Boolean.class).single();
    } catch (DataIntegrityViolationException e) {
      throw duplicateDomain(e);
    }
    if (!updated) {
      throw ApiException.notFound();
    }
    return get(id);
  }

  private static ApiException duplicateDomain(DataIntegrityViolationException e) {
    String message = e.getMostSpecificCause() == null ? "" : e.getMostSpecificCause().getMessage();
    if (message != null && message.contains("tenant_domain")) {
      return ApiException.validation(List.of(new FieldError("domains", "A domain is already used by another shop")));
    }
    return ApiException.validation(List.of(new FieldError("domains", "The tenant could not be saved")));
  }

  private static Clean validate(
      String name, String publicUrl, List<String> adminEmails, String adminNotifyEmail, List<String> domains) {
    List<FieldError> errors = new ArrayList<>();
    String cleanName = cleanName(name, errors);
    String cleanUrl = cleanPublicUrl(publicUrl, errors);
    List<String> cleanAdminEmails = cleanEmails(adminEmails, "adminEmails", errors);
    String cleanNotify = cleanNotifyEmail(adminNotifyEmail, errors);
    List<String> cleanDomains = cleanDomains(domains, cleanUrl, errors);
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    return new Clean(cleanName, cleanUrl, cleanAdminEmails, cleanNotify, cleanDomains);
  }

  private static String cleanName(String name, List<FieldError> errors) {
    String value = name == null ? "" : name.trim();
    if (value.isEmpty()) {
      errors.add(new FieldError("name", "Required"));
      return null;
    }
    if (value.length() > 100) {
      errors.add(new FieldError("name", "At most 100 characters"));
      return null;
    }
    return value;
  }

  private static String cleanPublicUrl(String publicUrl, List<FieldError> errors) {
    String value = publicUrl == null ? "" : publicUrl.trim();
    if (value.isEmpty()) {
      errors.add(new FieldError("publicUrl", "Required"));
      return null;
    }
    try {
      URI uri = URI.create(value);
      String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
      if ((!scheme.equals("http") && !scheme.equals("https")) || uri.getHost() == null
          || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
          || (uri.getPath() != null && !uri.getPath().isEmpty() && !uri.getPath().equals("/"))) {
        errors.add(new FieldError("publicUrl", "Must be an http or https address without a path or query"));
        return null;
      }
      String host = uri.getHost().toLowerCase(Locale.ROOT);
      return scheme + "://" + host + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
    } catch (IllegalArgumentException e) {
      errors.add(new FieldError("publicUrl", "Must be an http or https address"));
      return null;
    }
  }

  private static List<String> cleanEmails(List<String> emails, String field, List<FieldError> errors) {
    if (emails == null) {
      return List.of();
    }
    Set<String> clean = new LinkedHashSet<>();
    for (String raw : emails) {
      String email = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
      if (email.isEmpty()) {
        continue;
      }
      if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
        errors.add(new FieldError(field, "Enter valid email addresses"));
        return List.of();
      }
      clean.add(email);
    }
    return List.copyOf(clean);
  }

  private static String cleanNotifyEmail(String email, List<FieldError> errors) {
    String value = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    if (value.isEmpty()) {
      return null;
    }
    if (value.length() > 254 || !EMAIL.matcher(value).matches()) {
      errors.add(new FieldError("adminNotifyEmail", "Enter a valid email address"));
      return null;
    }
    return value;
  }

  private static List<String> cleanDomains(List<String> domains, String publicUrl, List<FieldError> errors) {
    if (domains == null || domains.isEmpty()) {
      errors.add(new FieldError("domains", "At least one domain is required"));
      return List.of();
    }
    Set<String> clean = new LinkedHashSet<>();
    for (String raw : domains) {
      String host = TenantDirectory.normalizeHost(raw);
      if (host.isEmpty() || host.length() > 253 || host.chars().anyMatch(c ->
          Character.isWhitespace(c) || c == '/' || c == '\\' || c == '@' || c == '?' || c == '#')) {
        errors.add(new FieldError("domains", "Enter valid website addresses"));
        continue;
      }
      clean.add(host);
    }
    if (clean.isEmpty()) {
      return List.of();
    }
    if (publicUrl != null) {
      String host = TenantDirectory.normalizeHost(URI.create(publicUrl).getHost());
      if (!clean.contains(host)) {
        errors.add(new FieldError("domains", "Must include the public URL's host " + host));
      }
    }
    return List.copyOf(clean);
  }

  private static List<String> splitEmails(String value) {
    if (value == null || value.isBlank()) {
      return List.of();
    }
    Set<String> emails = new LinkedHashSet<>();
    for (String part : value.split(",")) {
      String email = part.trim().toLowerCase(Locale.ROOT);
      if (!email.isEmpty()) {
        emails.add(email);
      }
    }
    return List.copyOf(emails);
  }
}

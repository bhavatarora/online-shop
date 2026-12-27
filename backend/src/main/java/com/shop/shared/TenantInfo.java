package com.shop.shared;

import java.util.List;
import java.util.UUID;

/** The tenant resolved from the request's website address. */
public record TenantInfo(
    UUID id, String name, String publicUrl, String hostname, List<String> adminEmails, String adminNotifyEmail) {

  public TenantInfo {
    adminEmails = adminEmails == null ? List.of() : List.copyOf(adminEmails);
  }

  public TenantInfo(UUID id, String name, String publicUrl, String hostname) {
    this(id, name, publicUrl, hostname, List.of(), null);
  }

  public String siteUrl(String path) {
    String base = publicUrl == null ? "" : publicUrl.replaceAll("/+$", "");
    return base + path;
  }
}

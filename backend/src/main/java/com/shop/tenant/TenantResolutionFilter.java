package com.shop.tenant;

import com.shop.shared.ApiErrorWriter;
import com.shop.shared.ErrorCode;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Chooses the shop from the website address. The frontend forwards the visitor's host in {@code X-Shop-Host}; direct
 * calls use the {@code Host} header. A tenant header from the browser is never used to choose the data.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class TenantResolutionFilter extends OncePerRequestFilter {

  public static final String FORWARDED_HOST = "X-Shop-Host";
  private static final String WEBHOOK_PATH = "/api/v1/payments/webhook/";

  private final TenantDirectory tenantDirectory;

  public TenantResolutionFilter(TenantDirectory tenantDirectory) {
    this.tenantDirectory = tenantDirectory;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getRequestURI().startsWith("/api/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String forwarded = request.getHeader(FORWARDED_HOST);
    String host = forwarded == null || forwarded.isBlank() ? request.getHeader("Host") : forwarded;
    if (host == null || host.isBlank()) {
      host = request.getServerName();
    }
    Optional<TenantInfo> tenant;
    try {
      tenant = resolveTenant(request, host);
    } catch (DataAccessException e) {
      ApiErrorWriter.write(response, ErrorCode.TRY_AGAIN);
      return;
    }
    if (tenant.isEmpty()) {
      ApiErrorWriter.write(response, ErrorCode.NOT_FOUND);
      return;
    }
    Optional<TenantInfo> previous = TenantContext.current();
    TenantContext.set(tenant.get());
    try {
      chain.doFilter(request, response);
    } finally {
      if (previous.isPresent()) {
        TenantContext.set(previous.get());
      } else {
        TenantContext.clear();
      }
    }
  }

  /**
   * Payment providers may call one shared backend address. The per-tenant webhook URL carries the tenant ID in the
   * path, so it does not depend on a Host header or a forwarded shop host.
   */
  private Optional<TenantInfo> resolveTenant(HttpServletRequest request, String host) {
    String path = request.getRequestURI();
    if (!path.startsWith(WEBHOOK_PATH)) {
      return tenantDirectory.resolve(host);
    }
    String[] parts = path.substring(WEBHOOK_PATH.length()).split("/", -1);
    if (parts.length != 2) {
      return tenantDirectory.resolve(host);
    }
    try {
      return tenantDirectory.find(UUID.fromString(parts[1]));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}

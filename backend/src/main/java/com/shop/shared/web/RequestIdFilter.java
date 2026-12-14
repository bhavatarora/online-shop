package com.shop.shared.web;

import com.shop.shared.Ids;
import com.shop.shared.RequestId;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request an ID (LLD section 2): in the log lines (MDC), in the {@code X-Request-Id} response header and
 * in error answers. An ID sent by the ingress is kept if it looks safe. Also marks API answers as private:
 * {@code Cache-Control: no-store} for everything except images.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestIdFilter extends OncePerRequestFilter {

  private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String incoming = request.getHeader(RequestId.HEADER);
    String id = incoming != null && SAFE_ID.matcher(incoming).matches() ? incoming : Ids.newId().toString();
    MDC.put(RequestId.MDC_KEY, id);
    response.setHeader(RequestId.HEADER, id);
    String path = request.getRequestURI();
    if (path.startsWith("/api/") && !path.startsWith("/api/v1/media/")) {
      response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    }
    try {
      chain.doFilter(request, response);
    } finally {
      MDC.remove(RequestId.MDC_KEY);
    }
  }

  @Override
  protected boolean shouldNotFilterAsyncDispatch() {
    return false;
  }
}

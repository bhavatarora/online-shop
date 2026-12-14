package com.shop.shared;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;

/**
 * Writes an API error (LLD section 2) where no controller is involved, such as Spring Security's 401 and 403.
 * The fields are fixed texts and IDs, so the JSON is built by hand.
 */
public final class ApiErrorWriter {

  private ApiErrorWriter() {}

  public static void write(HttpServletResponse response, ErrorCode code) throws IOException {
    if (response.isCommitted()) {
      return;
    }
    String requestId = RequestId.current();
    String json = "{\"status\":" + code.status().value()
        + ",\"code\":\"" + code.name()
        + "\",\"title\":\"" + code.title().replace("\"", "'")
        + "\"" + (requestId == null ? "" : ",\"requestId\":\"" + requestId + "\"")
        + "}";
    response.setStatus(code.status().value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.getWriter().write(json);
  }
}

package com.shop.notification.web;

import com.shop.notification.domain.Emails;
import com.shop.notification.domain.LiveUpdates;
import com.shop.notification.domain.Notices;
import com.shop.notification.domain.Notices.NoticePage;
import com.shop.shared.ApiException;
import com.shop.shared.CurrentUser;
import com.shop.shared.ErrorCode;
import com.shop.shared.LoggedInUser;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** The bell of customers and of the admins, and the live updates that tell their browsers to load it again. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Notifications")
class NotificationsController {

  private final Notices notices;
  private final LiveUpdates liveUpdates;
  private final Emails emails;

  NotificationsController(Notices notices, LiveUpdates liveUpdates, Emails emails) {
    this.notices = notices;
    this.liveUpdates = liveUpdates;
    this.emails = emails;
  }

  @GetMapping("/notifications")
  @Operation(summary = "The customer's notices, newest first, with how many are unread")
  public NoticePage mine(@RequestParam(required = false) Integer page) {
    return notices.page(CurrentUser.require().accountId(), PageQuery.of(page, PageQuery.PERSONAL_SIZE));
  }

  @PostMapping("/notifications/{id}/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Mark one of the customer's notices as read")
  public void readMine(@PathVariable UUID id) {
    notices.read(CurrentUser.require().accountId(), id);
  }

  @PostMapping("/notifications/read-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Mark all of the customer's notices as read")
  public void readAllMine() {
    notices.readAll(CurrentUser.require().accountId());
  }

  @GetMapping(path = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  @Operation(summary = "Live updates: \"refresh\" when the customer's notices change; does not keep the login alive")
  public SseEmitter myEvents(HttpServletRequest request, HttpServletResponse response) {
    LoggedInUser user = CurrentUser.require();
    return open(user.accountId().toString(), user, request, response);
  }

  @GetMapping("/admin/notifications")
  @Operation(summary = "The admins' shared notices, newest first, with how many are unread")
  public NoticePage admins(@RequestParam(required = false) Integer page) {
    return notices.page(null, PageQuery.of(page, PageQuery.PERSONAL_SIZE));
  }

  @PostMapping("/admin/notifications/{id}/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Mark one of the admins' notices as read, for all admins")
  public void readAdmins(@PathVariable UUID id) {
    notices.read(null, id);
  }

  @PostMapping("/admin/notifications/read-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Mark all of the admins' notices as read, for all admins")
  public void readAllAdmins() {
    notices.readAll(null);
  }

  @GetMapping(path = "/admin/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  @Operation(summary = "Live updates for the admins: \"refresh\" when their notices change")
  public SseEmitter adminEvents(HttpServletRequest request, HttpServletResponse response) {
    return open("ADMIN", CurrentUser.require(), request, response);
  }

  @PostMapping("/admin/messages/{id}/retry")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Send a failed email again")
  public void retryMessage(@PathVariable UUID id) {
    emails.retry(id);
  }

  private SseEmitter open(String reader, LoggedInUser user, HttpServletRequest request, HttpServletResponse response) {
    HttpSession session = request.getSession(false);
    if (session == null) {
      throw new ApiException(ErrorCode.LOGIN_REQUIRED);
    }
    // Proxies must pass each event on at once and keep none of it.
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
    response.setHeader("X-Accel-Buffering", "no");
    return liveUpdates.open(reader, user.userId(), session.getId());
  }
}

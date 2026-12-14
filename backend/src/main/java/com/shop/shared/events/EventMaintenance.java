package com.shop.shared.events;

import java.time.Duration;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Events are stored with the change that caused them and handled afterwards. If that fails, or the application stops in
 * between, they are handled again; every listener is safe to run twice.
 */
@Component
class EventMaintenance {

  private static final Duration REPEAT_AFTER = Duration.ofMinutes(5);
  private static final Duration KEEP_FINISHED = Duration.ofDays(7);

  private final IncompleteEventPublications incompleteEventPublications;
  private final CompletedEventPublications completedEventPublications;

  EventMaintenance(
      IncompleteEventPublications incompleteEventPublications, CompletedEventPublications completedEventPublications) {
    this.incompleteEventPublications = incompleteEventPublications;
    this.completedEventPublications = completedEventPublications;
  }

  @Scheduled(fixedDelayString = "${shop.jobs.repeat-events}", initialDelayString = "${shop.jobs.repeat-events}")
  void repeatUnfinished() {
    incompleteEventPublications.resubmitIncompletePublicationsOlderThan(REPEAT_AFTER);
  }

  @Scheduled(fixedDelayString = "${shop.jobs.delete-events}", initialDelay = 60_000)
  void deleteFinished() {
    completedEventPublications.deletePublicationsOlderThan(KEEP_FINISHED);
  }
}

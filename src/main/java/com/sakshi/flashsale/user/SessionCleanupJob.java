package com.sakshi.flashsale.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

// Only "when" and "only once across pods" live here; the delete itself is in SessionService
@Component
public class SessionCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(SessionCleanupJob.class);

    private final SessionService sessionService;

    public SessionCleanupJob(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    // lockAtMostFor: a crashed pod's lock frees itself; lockAtLeastFor: a pod with a slow clock can't re-run it
    @Scheduled(cron = "${auth.session.cleanup-cron}")
    @SchedulerLock(name = "deleteExpiredSessions", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void deleteExpiredSessions() {
        int deleted = sessionService.deleteExpiredSessions();
        log.info("Deleted {} expired sessions", deleted);
    }
}
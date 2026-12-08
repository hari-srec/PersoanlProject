package com.bakeflow.auth.infrastructure.scheduling;

import com.bakeflow.auth.application.SessionPurgeService;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily at 03:30 IST: deletes staff sessions and refresh tokens 30 days after they ended (TD-14, ADR-069). ShedLock
 * {@value #LOCK}: at most 30 minutes, at least 1 minute.
 */
@Component
public class SessionPurgeJob {

    static final String LOCK = "auth.session-purge";

    private final SessionPurgeService purge;

    public SessionPurgeJob(SessionPurgeService purge) {
        this.purge = purge;
    }

    @Scheduled(cron = "${bakeflow.auth.session-purge-cron:0 30 3 * * *}", zone = "Asia/Kolkata")
    @SchedulerLock(name = LOCK, lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeEndedSessions() {
        purge.purge();
    }
}

package com.bakeflow.auth.application;

import com.bakeflow.auth.infrastructure.persistence.StaffRefreshTokenRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffSessionRepository;
import com.bakeflow.shared.transaction.TransactionRetry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Housekeeping (TD-14, ADR-069, owner decision OQ-65): deletes staff sessions, and their refresh tokens, that ended
 * (expired or were revoked) more than {@link #RETENTION} ago. Session rows hold IP address and browser (personal
 * data, OQ-35), so they are not kept longer. Chunks of {@value #CHUNK}, each in its own transaction.
 */
@Service
public class SessionPurgeService {

    public static final Duration RETENTION = Duration.ofDays(30);
    static final int CHUNK = 500;

    private static final Logger log = LoggerFactory.getLogger(SessionPurgeService.class);

    private final StaffSessionRepository sessions;
    private final StaffRefreshTokenRepository tokens;
    private final TransactionRetry retry;
    private final Clock clock;

    public SessionPurgeService(
            StaffSessionRepository sessions, StaffRefreshTokenRepository tokens, TransactionRetry retry, Clock clock) {
        this.sessions = sessions;
        this.tokens = tokens;
        this.retry = retry;
        this.clock = clock;
    }

    /** Returns the number of sessions deleted. */
    public int purge() {
        Instant cutoff = clock.instant().minus(RETENTION);
        int deleted = 0;
        while (true) {
            Integer done = retry.inTransaction("auth.session-purge", () -> {
                List<Long> ids = sessions.findEndedBefore(cutoff, CHUNK);
                if (ids.isEmpty()) {
                    return 0;
                }
                tokens.deleteAllBySessionIds(ids);
                return sessions.deleteAllByIds(ids);
            });
            int count = done == null ? 0 : done;
            deleted += count;
            if (count < CHUNK) {
                break;
            }
        }
        if (deleted > 0) {
            log.info("Purged {} staff session(s) that ended before {}", deleted, cutoff);
        }
        return deleted;
    }
}

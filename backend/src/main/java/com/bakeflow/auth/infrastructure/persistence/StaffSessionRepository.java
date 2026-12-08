package com.bakeflow.auth.infrastructure.persistence;

import com.bakeflow.auth.domain.SessionRevocationReason;
import com.bakeflow.auth.domain.StaffSession;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Staff sessions (refresh token families). */
public interface StaffSessionRepository extends Repository<StaffSession, Long> {

    StaffSession save(StaffSession session);

    Optional<StaffSession> findById(Long id);

    /**
     * Revokes every not-yet-revoked session of a staff user (password change, lock on change-password, and in 3.2
     * deactivation and role change). Returns the number of sessions revoked.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update StaffSession s set s.revokedAt = :now, s.revokedReason = :reason"
            + " where s.staffUser.id = :staffUserId and s.revokedAt is null")
    int revokeAllActive(
            @Param("staffUserId") long staffUserId,
            @Param("reason") SessionRevocationReason reason,
            @Param("now") Instant now);

    /** Revokes every not-yet-revoked session of every staff member of an organization. Returns the count. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update StaffSession s set s.revokedAt = :now, s.revokedReason = :reason where s.revokedAt is null"
            + " and s.staffUser.id in (select u.id from StaffUser u where u.organizationId = :organizationId)")
    int revokeAllActiveOfOrganization(
            @Param("organizationId") long organizationId,
            @Param("reason") SessionRevocationReason reason,
            @Param("now") Instant now);

    /** Not revoked and not expired, newest first. */
    @Query("select s from StaffSession s where s.staffUser.id = :staffUserId and s.revokedAt is null"
            + " and s.expiresAt > :now order by s.createdAt desc")
    List<StaffSession> findActive(@Param("staffUserId") long staffUserId, @Param("now") Instant now);

    @Query("select s from StaffSession s where s.id = :id and s.staffUser.id = :staffUserId")
    Optional<StaffSession> findByIdAndStaffUserId(@Param("id") long id, @Param("staffUserId") long staffUserId);

    /** Active session count per staff member of an organization: rows of [staffUserId, count]. */
    @Query("select s.staffUser.id, count(s) from StaffSession s where s.staffUser.organizationId = :organizationId"
            + " and s.revokedAt is null and s.expiresAt > :now group by s.staffUser.id")
    List<Object[]> countActiveByOrganization(@Param("organizationId") long organizationId, @Param("now") Instant now);

    @Query("select count(s) from StaffSession s where s.staffUser.id = :staffUserId and s.revokedAt is null"
            + " and s.expiresAt > :now")
    long countActive(@Param("staffUserId") long staffUserId, @Param("now") Instant now);

    /** Purge (TD-14): sessions that ended (expired or revoked, whichever first) before {@code cutoff}, ascending. */
    @Query(
            value = "SELECT id FROM staff_session WHERE LEAST(expires_at, COALESCE(revoked_at, expires_at)) < :cutoff"
                    + " ORDER BY id LIMIT :limit",
            nativeQuery = true)
    List<Long> findEndedBefore(@Param("cutoff") java.time.Instant cutoff, @Param("limit") int limit);

    /** Purge (TD-14): deletes these sessions; their refresh tokens must be deleted first. */
    @Modifying
    @Query(value = "DELETE FROM staff_session WHERE id IN (:ids)", nativeQuery = true)
    int deleteAllByIds(@Param("ids") java.util.Collection<Long> ids);
}

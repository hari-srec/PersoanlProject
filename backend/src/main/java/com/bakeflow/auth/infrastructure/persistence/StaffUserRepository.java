package com.bakeflow.auth.infrastructure.persistence;

import com.bakeflow.auth.domain.StaffUser;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Staff accounts. Login bookkeeping is written with native UPDATEs that deliberately leave {@code version},
 * {@code updated_at} and {@code updated_by} untouched (ADR-040).
 */
public interface StaffUserRepository extends Repository<StaffUser, Long> {

    StaffUser save(StaffUser staffUser);

    void flush();

    Optional<StaffUser> findById(Long id);

    /** Look-up by an already normalised (lower-case) username, with the role loaded. */
    @Query("select s from StaffUser s join fetch s.role where s.username = :username")
    Optional<StaffUser> findByUsernameWithRole(@Param("username") String username);

    @Query("select s from StaffUser s join fetch s.role where s.id = :id")
    Optional<StaffUser> findByIdWithRole(@Param("id") long id);

    @Query("select s from StaffUser s join fetch s.role where s.organizationId = :organizationId")
    List<StaffUser> findAllByOrganizationIdWithRole(@Param("organizationId") long organizationId);

    /**
     * Increments {@code version} when it still equals {@code version} (changes stored in other tables, ADR-008).
     * Returns 0 when someone else changed the row first.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value = "UPDATE staff_user SET version = version + 1 WHERE id = :id AND version = :version",
            nativeQuery = true)
    int incrementVersion(@Param("id") long id, @Param("version") long version);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    /**
     * Active ORG_ADMINs of an organization, as a <b>locking read</b> ({@code FOR SHARE}) so it sees the latest
     * committed rows even inside a REPEATABLE READ snapshot; used after locking the organization row (ADR-047).
     */
    @Query(
            value = "SELECT COUNT(*) FROM staff_user s JOIN role r ON r.id = s.role_id WHERE s.organization_id ="
                    + " :organizationId AND s.is_active = TRUE AND r.code = 'ORG_ADMIN' FOR SHARE",
            nativeQuery = true)
    long countActiveOrgAdminsLocking(@Param("organizationId") long organizationId);

    /** Clears the lock and the failure counter (admin unlock, password reset). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value = "UPDATE staff_user SET failed_login_count = 0, last_failed_login_at = NULL, locked_until = NULL"
                    + " WHERE id = :id",
            nativeQuery = true)
    int clearLock(@Param("id") long id);

    /** Number of staff accounts; the bootstrap runs only when this is 0 (ADR-041). */
    long count();

    /** Writes the result of a failed attempt as computed by the lockout policy. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value = "UPDATE staff_user SET failed_login_count = :failedLoginCount, last_failed_login_at = :failedAt,"
                    + " locked_until = :lockedUntil WHERE id = :id",
            nativeQuery = true)
    int recordFailedLogin(
            @Param("id") long id,
            @Param("failedLoginCount") int failedLoginCount,
            @Param("failedAt") Instant failedAt,
            @Param("lockedUntil") @Nullable Instant lockedUntil);

    /** Clears the failure state and stores the login time. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value = "UPDATE staff_user SET failed_login_count = 0, last_failed_login_at = NULL, locked_until = NULL,"
                    + " last_login_at = :loginAt WHERE id = :id",
            nativeQuery = true)
    int recordSuccessfulLogin(@Param("id") long id, @Param("loginAt") Instant loginAt);
}

package com.bakeflow.auth.infrastructure.persistence;

import com.bakeflow.auth.domain.StaffRefreshToken;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Issued refresh tokens (hashes only). */
public interface StaffRefreshTokenRepository extends Repository<StaffRefreshToken, Long> {

    StaffRefreshToken save(StaffRefreshToken token);

    /**
     * Finds a token by hash and locks its row ({@code SELECT … FOR UPDATE}) until the transaction ends, so two
     * concurrent refreshes with the same token cannot both succeed (ADR-037). Must run inside a transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from StaffRefreshToken t join fetch t.session s join fetch s.staffUser where t.tokenHash = :hash")
    Optional<StaffRefreshToken> findByTokenHashForUpdate(@Param("hash") String tokenHash);

    /** Purge (TD-14): refresh tokens of these sessions. */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "DELETE FROM staff_refresh_token WHERE staff_session_id IN (:ids)", nativeQuery = true)
    int deleteAllBySessionIds(@org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);
}

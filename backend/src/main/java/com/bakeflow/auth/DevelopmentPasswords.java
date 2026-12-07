package com.bakeflow.auth;

/**
 * <b>Development only</b> (ADR-052): sets a known password on a staff account so the dev seeder's users can log in
 * with the documented dev password and without a forced change. The only implementation is a {@code @Profile("dev")}
 * bean, so this capability does not exist in any other environment.
 */
public interface DevelopmentPasswords {

    /** Checks the full password policy, stores the hash and clears "change required" and any temporary expiry. */
    void setKnownPassword(long staffId, String rawPassword);
}

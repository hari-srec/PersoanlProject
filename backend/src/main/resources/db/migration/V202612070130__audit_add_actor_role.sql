-- Module: audit (3.1) – NFR-29, ADR-043
-- Records the actor's role code at the time of the action ("who = user ID and role").
-- NULL for SYSTEM and ANONYMOUS actors and for rows written before module 3.1.

ALTER TABLE audit_log
    ADD COLUMN actor_role VARCHAR(30) NULL AFTER created_by;

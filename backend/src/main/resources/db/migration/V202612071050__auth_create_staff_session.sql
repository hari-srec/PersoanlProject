-- Module: auth (3.1) – NFR-14, ADR-037
-- One login on one device: the refresh token "family". Revoked once; never deleted by the application
-- (expired rows are purged by a job in module 3.6, TD-14).

CREATE TABLE staff_session
(
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    staff_user_id     BIGINT       NOT NULL,
    expires_at        DATETIME(6)  NOT NULL,
    last_refreshed_at DATETIME(6)  NULL,
    revoked_at        DATETIME(6)  NULL,
    revoked_reason    VARCHAR(30)  NULL,
    user_agent        VARCHAR(255) NULL,
    client_ip         VARCHAR(45)  NULL,
    created_at        DATETIME(6)  NOT NULL,
    created_by        VARCHAR(64)  NOT NULL,
    CONSTRAINT pk_staff_session PRIMARY KEY (id),
    CONSTRAINT fk_staff_session_staff_user_id FOREIGN KEY (staff_user_id) REFERENCES staff_user (id),
    CONSTRAINT ck_staff_session_revoked_reason CHECK (revoked_reason IS NULL OR revoked_reason IN
                                                      ('LOGOUT', 'REUSE_DETECTED', 'PASSWORD_CHANGED',
                                                       'ACCOUNT_LOCKED', 'ACCOUNT_DEACTIVATED', 'ROLE_CHANGED',
                                                       'ADMIN_REVOKED')),
    CONSTRAINT ck_staff_session_revocation_consistent CHECK ((revoked_at IS NULL) = (revoked_reason IS NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_staff_session_staff_user_id_revoked_at ON staff_session (staff_user_id, revoked_at);
CREATE INDEX idx_staff_session_expires_at ON staff_session (expires_at);

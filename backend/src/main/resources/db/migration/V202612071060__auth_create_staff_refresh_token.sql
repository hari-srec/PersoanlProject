-- Module: auth (3.1) – NFR-14, ADR-037
-- Every refresh token issued for a session. Only the SHA-256 hash (lower-case hex) is stored, never the token.
-- used_at is set when the token is rotated; presenting a used token is reuse and revokes the session.

CREATE TABLE staff_refresh_token
(
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    staff_session_id BIGINT      NOT NULL,
    token_hash       CHAR(64)    NOT NULL,
    expires_at       DATETIME(6) NOT NULL,
    used_at          DATETIME(6) NULL,
    created_at       DATETIME(6) NOT NULL,
    created_by       VARCHAR(64) NOT NULL,
    CONSTRAINT pk_staff_refresh_token PRIMARY KEY (id),
    CONSTRAINT uk_staff_refresh_token_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_staff_refresh_token_staff_session_id FOREIGN KEY (staff_session_id) REFERENCES staff_session (id),
    CONSTRAINT ck_staff_refresh_token_token_hash_format CHECK (REGEXP_LIKE(token_hash, '^[0-9a-f]{64}$', 'c'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_staff_refresh_token_staff_session_id ON staff_refresh_token (staff_session_id);

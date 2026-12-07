-- Module: auth (3.1) – AS-22, ADR-036
-- Reference table: which role holds which permission (source of truth: documentation/06-security/permission-matrix.md).

CREATE TABLE role_permission
(
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    role_id       BIGINT      NOT NULL,
    permission_id BIGINT      NOT NULL,
    created_at    DATETIME(6) NOT NULL,
    created_by    VARCHAR(64) NOT NULL,
    CONSTRAINT pk_role_permission PRIMARY KEY (id),
    CONSTRAINT uk_role_permission_role_id_permission_id UNIQUE (role_id, permission_id),
    CONSTRAINT fk_role_permission_role_id FOREIGN KEY (role_id) REFERENCES role (id),
    CONSTRAINT fk_role_permission_permission_id FOREIGN KEY (permission_id) REFERENCES permission (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_role_permission_permission_id ON role_permission (permission_id);

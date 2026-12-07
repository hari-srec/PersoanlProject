-- Module: organization (3.2) – FR-ADM-02, AS-32, ADR-046
-- Weekly schedule: exactly seven rows per branch (ISO day 1 = Monday), local IST times, no overnight opening.

CREATE TABLE branch_opening_hours
(
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    branch_id   BIGINT      NOT NULL,
    day_of_week TINYINT     NOT NULL,
    is_closed   BOOLEAN     NOT NULL DEFAULT FALSE,
    opens_at    TIME        NULL,
    closes_at   TIME        NULL,
    created_at  DATETIME(6) NOT NULL,
    created_by  VARCHAR(64) NOT NULL,
    updated_at  DATETIME(6) NOT NULL,
    updated_by  VARCHAR(64) NOT NULL,
    version     BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_branch_opening_hours PRIMARY KEY (id),
    CONSTRAINT uk_branch_opening_hours_branch_id_day_of_week UNIQUE (branch_id, day_of_week),
    CONSTRAINT fk_branch_opening_hours_branch_id FOREIGN KEY (branch_id) REFERENCES branch (id),
    CONSTRAINT ck_branch_opening_hours_day CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT ck_branch_opening_hours_times
        CHECK ((is_closed AND opens_at IS NULL AND closes_at IS NULL)
            OR (NOT is_closed AND opens_at IS NOT NULL AND closes_at IS NOT NULL AND opens_at < closes_at))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

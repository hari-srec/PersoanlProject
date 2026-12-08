-- Module: shared (3.6) – ADR-025: ShedLock's lock table. One row per scheduled job name; a job runs only while it
-- holds the row's lock (lock_until in the future). Times are database UTC (ShedLock usingDbTime()).

CREATE TABLE shedlock
(
    name       VARCHAR(64)  NOT NULL,
    lock_until DATETIME(3)  NOT NULL,
    locked_at  DATETIME(3)  NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    CONSTRAINT pk_shedlock PRIMARY KEY (name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

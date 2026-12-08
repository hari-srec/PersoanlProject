-- Module: catalog (3.3) – FR-ADM-05, OQ-08: product categories of an organization.

CREATE TABLE category
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    organization_id BIGINT       NOT NULL,
    name            VARCHAR(100) NOT NULL,
    description     VARCHAR(500) NULL,
    display_order   INT          NOT NULL DEFAULT 0,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_category PRIMARY KEY (id),
    CONSTRAINT uk_category_organization_id_name UNIQUE (organization_id, name),
    CONSTRAINT uk_category_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_category_organization_id FOREIGN KEY (organization_id) REFERENCES organization (id),
    CONSTRAINT ck_category_display_order CHECK (display_order >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Module: catalog (3.3) – ADR-031, ADR-059: image metadata; files live in FileStorage under a random key.

CREATE TABLE product_image
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    organization_id BIGINT      NOT NULL,
    product_id      BIGINT      NOT NULL,
    storage_key     VARCHAR(64) NOT NULL,
    content_type    VARCHAR(20) NOT NULL,
    size_bytes      INT         NOT NULL,
    width           INT         NOT NULL,
    height          INT         NOT NULL,
    display_order   INT         NOT NULL DEFAULT 0,
    created_at      DATETIME(6) NOT NULL,
    created_by      VARCHAR(64) NOT NULL,
    CONSTRAINT pk_product_image PRIMARY KEY (id),
    CONSTRAINT uk_product_image_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_product_image_org_product FOREIGN KEY (organization_id, product_id) REFERENCES product (organization_id, id),
    CONSTRAINT ck_product_image_content_type CHECK (REGEXP_LIKE(content_type, '^image/(jpeg|png)$', 'c')),
    CONSTRAINT ck_product_image_storage_key CHECK (REGEXP_LIKE(storage_key, '^[0-9a-f]{32}[.](jpg|png)$', 'c')),
    CONSTRAINT ck_product_image_size CHECK (size_bytes > 0 AND width > 0 AND height > 0 AND display_order >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_product_image_org_product ON product_image (organization_id, product_id);

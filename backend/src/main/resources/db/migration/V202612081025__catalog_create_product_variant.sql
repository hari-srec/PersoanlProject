-- Module: catalog (3.3) – FR-ADM-04, OQ-09, OQ-19: sellable items; SKU upper case, unique per organization, immutable.

CREATE TABLE product_variant
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    organization_id BIGINT       NOT NULL,
    product_id      BIGINT       NOT NULL,
    sku             VARCHAR(40)  NOT NULL,
    name            VARCHAR(100) NOT NULL,
    display_order   INT          NOT NULL DEFAULT 0,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_product_variant PRIMARY KEY (id),
    CONSTRAINT uk_product_variant_organization_id_sku UNIQUE (organization_id, sku),
    CONSTRAINT uk_product_variant_product_id_name UNIQUE (product_id, name),
    CONSTRAINT uk_product_variant_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_product_variant_org_product FOREIGN KEY (organization_id, product_id) REFERENCES product (organization_id, id),
    CONSTRAINT ck_product_variant_sku_format CHECK (REGEXP_LIKE(sku, '^[A-Z0-9][A-Z0-9-]{1,39}$', 'c')),
    CONSTRAINT ck_product_variant_display_order CHECK (display_order >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_product_variant_org_product ON product_variant (organization_id, product_id);

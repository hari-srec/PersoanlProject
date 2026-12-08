-- Module: catalog (3.3) – FR-ADM-04, ADR-055: products; every sellable item is a variant (product_variant).

CREATE TABLE product
(
    id                       BIGINT        NOT NULL AUTO_INCREMENT,
    organization_id          BIGINT        NOT NULL,
    category_id              BIGINT        NOT NULL,
    hsn_code_id              BIGINT        NOT NULL,
    name                     VARCHAR(150)  NOT NULL,
    description              VARCHAR(2000) NULL,
    food_type                VARCHAR(10)   NOT NULL,
    storage_type             VARCHAR(10)   NOT NULL DEFAULT 'AMBIENT',
    default_shelf_life_hours INT           NOT NULL,
    is_active                BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_product PRIMARY KEY (id),
    CONSTRAINT uk_product_organization_id_name UNIQUE (organization_id, name),
    CONSTRAINT uk_product_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_product_org_category FOREIGN KEY (organization_id, category_id) REFERENCES category (organization_id, id),
    CONSTRAINT fk_product_org_hsn_code FOREIGN KEY (organization_id, hsn_code_id) REFERENCES hsn_code (organization_id, id),
    CONSTRAINT ck_product_food_type CHECK (REGEXP_LIKE(food_type, '^(VEG|EGG|NON_VEG)$', 'c')),
    CONSTRAINT ck_product_storage_type CHECK (REGEXP_LIKE(storage_type, '^(AMBIENT|CHILLED|FROZEN)$', 'c')),
    CONSTRAINT ck_product_shelf_life CHECK (default_shelf_life_hours BETWEEN 1 AND 8760)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_product_org_category ON product (organization_id, category_id);
CREATE INDEX idx_product_org_hsn_code ON product (organization_id, hsn_code_id);

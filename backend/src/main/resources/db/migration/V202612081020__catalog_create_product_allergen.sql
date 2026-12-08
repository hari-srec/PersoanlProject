-- Module: catalog (3.3) – FR-ADM-04: allergens declared for a product (FSSAI labelling list, case-sensitive codes).

CREATE TABLE product_allergen
(
    product_id BIGINT      NOT NULL,
    allergen   VARCHAR(20) NOT NULL,
    CONSTRAINT pk_product_allergen PRIMARY KEY (product_id, allergen),
    CONSTRAINT fk_product_allergen_product_id FOREIGN KEY (product_id) REFERENCES product (id),
    CONSTRAINT ck_product_allergen_allergen CHECK (REGEXP_LIKE(allergen,
        '^(GLUTEN|CRUSTACEANS|MILK|EGG|FISH|PEANUTS|TREE_NUTS|SOY|SULPHITES|SESAME)$', 'c'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

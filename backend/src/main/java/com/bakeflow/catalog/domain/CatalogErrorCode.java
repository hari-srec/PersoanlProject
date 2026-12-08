package com.bakeflow.catalog.domain;

import com.bakeflow.shared.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** Error codes of the catalog module (catalog-api.md §10). Codes are {@code "CATALOG_" + name()}. */
public enum CatalogErrorCode implements ErrorCode {
    CATEGORY_NAME_TAKEN(HttpStatus.CONFLICT, "Category name already used"),
    CATEGORY_INACTIVE(HttpStatus.CONFLICT, "Category inactive"),
    HSN_CODE_TAKEN(HttpStatus.CONFLICT, "HSN code already defined"),
    PRODUCT_NAME_TAKEN(HttpStatus.CONFLICT, "Product name already used"),
    SKU_TAKEN(HttpStatus.CONFLICT, "SKU already used"),
    EFFECTIVE_DATE_IN_PAST(HttpStatus.UNPROCESSABLE_CONTENT, "Effective date in the past"),
    PERIOD_CONFLICT(HttpStatus.CONFLICT, "Effective period conflict"),
    PERIOD_NOT_CANCELLABLE(HttpStatus.CONFLICT, "Period cannot be cancelled"),
    VARIANT_NOT_SELLABLE(HttpStatus.CONFLICT, "Variant not sellable"),
    VARIANT_INACTIVE(HttpStatus.CONFLICT, "Variant inactive"),
    IMAGE_INVALID(HttpStatus.BAD_REQUEST, "Invalid image"),
    IMAGE_LIMIT(HttpStatus.CONFLICT, "Too many images");

    private final HttpStatus status;
    private final String title;

    CatalogErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    @Override
    public String code() {
        return "CATALOG_" + name();
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String title() {
        return title;
    }
}

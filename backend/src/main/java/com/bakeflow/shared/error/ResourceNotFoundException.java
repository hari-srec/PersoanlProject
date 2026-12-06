package com.bakeflow.shared.error;

/**
 * A requested resource does not exist, <b>or belongs to another organization</b> (existence is never revealed,
 * ADR-028). Maps to HTTP 404.
 */
public class ResourceNotFoundException extends BakeFlowException {

    public ResourceNotFoundException(String resourceType, Object id) {
        super(SharedErrorCode.RESOURCE_NOT_FOUND, resourceType + " " + id + " was not found.");
    }
}

package com.bakeflow.shared.security;

/**
 * Branch scope check used by {@link AccessRuleInterceptor} (implemented by the organization module's
 * {@code BranchAccessService}; shared cannot depend on organization). Both methods read the caller from the security
 * context and current database data, and either return normally or throw the documented exception: {@code 404}
 * (unknown branch or another organization), {@code 403 ORGANIZATION_BRANCH_ACCESS_DENIED},
 * {@code 403 ORGANIZATION_INACTIVE}, and for writes {@code 409 ORGANIZATION_BRANCH_INACTIVE}.
 */
public interface BranchScopeGuard {

    void checkRead(long branchId);

    void checkWrite(long branchId);
}

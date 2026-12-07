/**
 * Organization, branches and employees (module 3.2): the organization profile and settings, branches with opening
 * hours, staff branch assignments and branch access. The root package is the published interface (permission
 * constants; later {@code BranchAccessApi} and {@code OrganizationSettingsApi}); sub-packages are internal.
 */
@ApplicationModule(displayName = "Organization")
@NullMarked
package com.bakeflow.organization;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;

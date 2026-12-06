/**
 * Audit framework (BR-15, NFR-29). Other modules record audit entries through the published interface in
 * this package; everything in sub-packages is internal.
 */
@ApplicationModule(displayName = "Audit")
package com.bakeflow.audit;

import org.springframework.modulith.ApplicationModule;

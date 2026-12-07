package com.bakeflow.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.shared.security.InactiveBranchAllowed;
import com.bakeflow.shared.security.RequiresBranchPermission;
import com.bakeflow.shared.security.RequiresBranchWritePermission;
import com.bakeflow.shared.security.RequiresPermission;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Proves each ADR-048 branch rule fails on a bad example and passes on good ones. */
class BranchRuleSelfTest {

    @RestController
    static class Compliant {
        @GetMapping("/b/{branchId}")
        @RequiresBranchPermission("P")
        public String read(@PathVariable long branchId) {
            return "";
        }

        @PutMapping("/b/{branchId}")
        @RequiresBranchWritePermission("P")
        public String write(@PathVariable("branchId") long id) {
            return "";
        }

        @PostMapping("/b/{branchId}/reactivate")
        @RequiresBranchPermission("P")
        @InactiveBranchAllowed
        public String reactivate(@PathVariable long branchId) {
            return "";
        }

        @GetMapping("/organizations/{organizationId}")
        @RequiresPermission("P")
        public String notBranchScoped(@PathVariable long organizationId) {
            return "";
        }
    }

    @RestController
    static class PlainPermissionWithBranchId {
        @GetMapping("/b/{branchId}/items")
        @RequiresPermission("P")
        public String items(@PathVariable long branchId) {
            return "";
        }
    }

    @RestController
    static class ReadVariantOnWrite {
        @DeleteMapping("/b/{branchId}/items/{id}")
        @RequiresBranchPermission("P")
        public String delete(@PathVariable long branchId, @PathVariable long id) {
            return "";
        }

        @RequestMapping("/b/{branchId}/any")
        @RequiresBranchPermission("P")
        public String anyMethod(@PathVariable long branchId) {
            return "";
        }
    }

    @RestController
    static class BranchAnnotationWithoutBranchId {
        @GetMapping("/b/{id}")
        @RequiresBranchPermission("P")
        public String read(@PathVariable long id) {
            return "";
        }
    }

    @RestController
    static class MisusedInactiveBranchAllowed {
        @GetMapping("/b/{branchId}")
        @RequiresBranchPermission("P")
        @InactiveBranchAllowed
        public String read(@PathVariable long branchId) {
            return "";
        }

        @PutMapping("/b/{branchId}")
        @RequiresBranchWritePermission("P")
        @InactiveBranchAllowed
        public String write(@PathVariable long branchId) {
            return "";
        }
    }

    @Test
    void compliantControllerPassesEveryRule() {
        for (ArchRule rule : new ArchRule[] {
            ArchitectureRules.BRANCH_ID_ENDPOINTS_ARE_BRANCH_SCOPED,
            ArchitectureRules.BRANCH_WRITES_USE_THE_WRITE_VARIANT,
            ArchitectureRules.BRANCH_ANNOTATIONS_HAVE_A_BRANCH_ID,
            ArchitectureRules.INACTIVE_BRANCH_ALLOWED_ONLY_ON_READ_VARIANT_WRITES,
            ArchitectureRules.EVERY_ENDPOINT_DECLARES_EXACTLY_ONE_ACCESS_RULE
        }) {
            assertThat(evaluate(rule, Compliant.class).hasViolation())
                    .as(rule.getDescription())
                    .isFalse();
        }
    }

    @Test
    void branchIdWithAPlainPermissionFails() {
        assertThat(report(ArchitectureRules.BRANCH_ID_ENDPOINTS_ARE_BRANCH_SCOPED, PlainPermissionWithBranchId.class))
                .contains("items(long) has a branchId path variable but no branch annotation");
    }

    @Test
    void readVariantOnAWriteFails() {
        assertThat(report(ArchitectureRules.BRANCH_WRITES_USE_THE_WRITE_VARIANT, ReadVariantOnWrite.class))
                .contains("delete(long, long) writes to a branch")
                .contains("anyMethod(long) writes to a branch");
    }

    @Test
    void branchAnnotationWithoutBranchIdFails() {
        assertThat(report(ArchitectureRules.BRANCH_ANNOTATIONS_HAVE_A_BRANCH_ID, BranchAnnotationWithoutBranchId.class))
                .contains("is branch-scoped but has no @PathVariable branchId");
    }

    @Test
    void inactiveBranchAllowedOnAReadOrWithTheWriteVariantFails() {
        String report = report(
                ArchitectureRules.INACTIVE_BRANCH_ALLOWED_ONLY_ON_READ_VARIANT_WRITES,
                MisusedInactiveBranchAllowed.class);
        assertThat(report).contains("read(long) misuses").contains("write(long) misuses");
    }

    private static EvaluationResult evaluate(ArchRule rule, Class<?> controller) {
        JavaClasses classes = new ClassFileImporter().importClasses(controller);
        return rule.evaluate(classes);
    }

    private static String report(ArchRule rule, Class<?> controller) {
        EvaluationResult result = evaluate(rule, controller);
        assertThat(result.hasViolation()).isTrue();
        return result.getFailureReport().toString();
    }
}

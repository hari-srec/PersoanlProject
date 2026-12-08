package com.bakeflow;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.bakeflow.architecture.ArchitectureRules;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

/** Layer rules inside modules (coding conventions §2.2). Rules between modules are checked by ModularityTest. */
@AnalyzeClasses(packages = "com.bakeflow", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule controllersDoNotUseRepositories = noClasses()
            .that()
            .areAnnotatedWith(RestController.class)
            .should()
            .dependOnClassesThat()
            .areAssignableTo(org.springframework.data.repository.Repository.class)
            .because("controllers call application services, never repositories");

    @ArchTest
    static final ArchRule domainDoesNotDependOnOuterLayersOrWeb = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..api..", "..application..", "..infrastructure..", "org.springframework.web..")
            .because("the domain layer holds pure business logic");

    @ArchTest
    static final ArchRule transactionalMethodsOnlyInApplicationLayer = methods()
            .that()
            .areAnnotatedWith(Transactional.class)
            .should()
            .beDeclaredInClassesThat()
            .resideInAPackage("..application..")
            .because("transaction boundaries belong to application services");

    @ArchTest
    static final ArchRule transactionalClassesOnlyInApplicationLayer = classes()
            .that()
            .areAnnotatedWith(Transactional.class)
            .should()
            .resideInAPackage("..application..")
            .allowEmptyShould(true)
            .because("transaction boundaries belong to application services");

    @ArchTest
    static final ArchRule controllersNeverReturnEntities = methods()
            .that()
            .areDeclaredInClassesThat()
            .areAnnotatedWith(RestController.class)
            .and()
            .arePublic()
            .should()
            .notHaveRawReturnType(describe("a JPA entity", (JavaClass c) -> c.isAnnotatedWith(Entity.class)))
            .because("API responses are DTO records, never entities");

    /** ADR-042: deny by default (rule defined in {@link ArchitectureRules}, self-tested in AccessRuleSelfTest). */
    @ArchTest
    static final ArchRule everyEndpointDeclaresExactlyOneAccessRule =
            ArchitectureRules.EVERY_ENDPOINT_DECLARES_EXACTLY_ONE_ACCESS_RULE;

    @ArchTest
    static final ArchRule mappersUseSharedConfig = ArchitectureRules.MAPPERS_USE_SHARED_CONFIG;

    /** ADR-049: no unscoped look-ups of organization-owned rows (self-tested in ScopedRepositoryRuleSelfTest). */
    @ArchTest
    static final ArchRule organizationOwnedRepositoriesAreScoped =
            ArchitectureRules.ORGANIZATION_OWNED_REPOSITORIES_ARE_SCOPED;

    /** ADR-048 branch rules (self-tested in BranchRuleSelfTest). */
    @ArchTest
    static final ArchRule branchIdEndpointsAreBranchScoped = ArchitectureRules.BRANCH_ID_ENDPOINTS_ARE_BRANCH_SCOPED;

    @ArchTest
    static final ArchRule branchWritesUseTheWriteVariant = ArchitectureRules.BRANCH_WRITES_USE_THE_WRITE_VARIANT;

    @ArchTest
    static final ArchRule branchAnnotationsHaveABranchId = ArchitectureRules.BRANCH_ANNOTATIONS_HAVE_A_BRANCH_ID;

    @ArchTest
    static final ArchRule inactiveBranchAllowedOnlyOnReadVariantWrites =
            ArchitectureRules.INACTIVE_BRANCH_ALLOWED_ONLY_ON_READ_VARIANT_WRITES;

    /** ADR-063, NFR-30: no update/delete paths for the ledger and other append-only tables (LedgerRuleSelfTest). */
    @ArchTest
    static final ArchRule appendOnlyTablesHaveNoUpdateOrDeletePaths =
            ArchitectureRules.APPEND_ONLY_TABLES_HAVE_NO_UPDATE_OR_DELETE_PATHS;

    @ArchTest
    static final ArchRule immutableEntitiesAreListedAndHaveNoSetters =
            ArchitectureRules.IMMUTABLE_ENTITIES_ARE_LISTED_AND_HAVE_NO_SETTERS;
}

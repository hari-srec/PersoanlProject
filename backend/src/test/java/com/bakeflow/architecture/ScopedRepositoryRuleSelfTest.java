package com.bakeflow.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.shared.domain.OrganizationOwned;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.EvaluationResult;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.Repository;

/** Proves that the ADR-049 scoped-repository rule really fails for unscoped look-ups of organization-owned rows. */
class ScopedRepositoryRuleSelfTest {

    static class Owned implements OrganizationOwned {
        @Override
        public Long getOrganizationId() {
            return 1L;
        }
    }

    static class TenantRoot {}

    interface ScopedRepository extends Repository<Owned, Long> {
        Optional<Owned> findByIdAndOrganizationId(Long id, Long organizationId);
    }

    interface DeclaresFindById extends Repository<Owned, Long> {
        Optional<Owned> findById(Long id);
    }

    interface ExtendsJpaRepository extends JpaRepository<Owned, Long> {}

    interface ExtendsCrudRepository extends CrudRepository<Owned, Long> {}

    interface BaseScoped extends Repository<Owned, Long> {}

    interface InheritsThroughOwnBase extends BaseScoped {
        boolean existsById(Long id);
    }

    interface TenantRootRepository extends Repository<TenantRoot, Long> {
        Optional<TenantRoot> findById(Long id);
    }

    @Test
    void passesForScopedRepositoryAndForNonOwnedEntities() {
        assertThat(evaluate(ScopedRepository.class, TenantRootRepository.class).hasViolation())
                .isFalse();
    }

    @Test
    void failsWhenFindByIdIsDeclared() {
        EvaluationResult result = evaluate(DeclaresFindById.class);
        assertThat(result.hasViolation()).isTrue();
        assertThat(result.getFailureReport().toString()).contains("DeclaresFindById exposes unscoped [findById]");
    }

    @Test
    void failsForInheritedCrudAndJpaMethods() {
        assertThat(evaluate(ExtendsJpaRepository.class).getFailureReport().toString())
                .contains("findAll", "findById", "existsById", "deleteById", "getReferenceById");
        assertThat(evaluate(ExtendsCrudRepository.class).getFailureReport().toString())
                .contains("findAll", "findById", "existsById", "deleteById");
    }

    @Test
    void findsTheEntityTypeThroughOwnBaseInterfaces() {
        assertThat(ArchitectureRules.entityTypeOf(InheritsThroughOwnBase.class)).contains(Owned.class);
        assertThat(evaluate(InheritsThroughOwnBase.class).getFailureReport().toString())
                .contains("[existsById]");
    }

    private static EvaluationResult evaluate(Class<?>... repositories) {
        JavaClasses classes = new ClassFileImporter().importClasses(repositories);
        return ArchitectureRules.ORGANIZATION_OWNED_REPOSITORIES_ARE_SCOPED.evaluate(classes);
    }
}

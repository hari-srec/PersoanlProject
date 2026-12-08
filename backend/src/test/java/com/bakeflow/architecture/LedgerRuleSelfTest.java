package com.bakeflow.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.EvaluationResult;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.Repository;

/**
 * Proves the append-only rule (ADR-063) really fails for update and delete paths of ledger-like tables. The fake
 * entities carry no {@code @Entity}, so Hibernate's entity scan ignores them.
 */
class LedgerRuleSelfTest {

    @Immutable
    @Table(name = "stock_movement")
    static class StockMovement {}

    @Immutable
    @Table(name = "unlisted_log")
    static class UnlistedLog {
        void setValue(String value) {
            // a setter on an append-only entity
        }
    }

    @Table(name = "inventory_batch")
    static class Batch {}

    interface AppendOnlyRepository extends Repository<StockMovement, Long> {
        StockMovement save(StockMovement movement);
    }

    interface DeletesMovements extends Repository<StockMovement, Long> {
        void deleteByBatchId(Long batchId);
    }

    interface ModifyingQueryOnMovements extends Repository<StockMovement, Long> {
        @Modifying
        @Query("select 1")
        int sneaky();
    }

    interface CrudOnMovements extends CrudRepository<StockMovement, Long> {}

    interface BatchRepositoryUpdatingLedger extends Repository<Batch, Long> {
        @Modifying
        @Query(value = "UPDATE stock_movement SET quantity = 0", nativeQuery = true)
        int rewriteLedger();

        @Modifying
        @Query("delete from StockMovement m where m.batchId = 1")
        int purgeLedger();
    }

    interface BatchRepositoryUpdatingBatches extends Repository<Batch, Long> {
        @Modifying
        @Query(value = "UPDATE inventory_batch SET version = version + 1", nativeQuery = true)
        int touch();
    }

    @Test
    void passesForSaveOnlyRepositoriesAndUpdatesOfMutableTables() {
        assertThat(evaluate(AppendOnlyRepository.class, BatchRepositoryUpdatingBatches.class)
                        .hasViolation())
                .isFalse();
    }

    @Test
    void failsForDeleteMethodsModifyingQueriesAndInheritedCrudDeletes() {
        assertThat(report(DeletesMovements.class)).contains("deleteByBatchId");
        assertThat(report(ModifyingQueryOnMovements.class)).contains("sneaky");
        assertThat(report(CrudOnMovements.class)).contains("deleteById", "deleteAll");
    }

    @Test
    void failsForQueriesOfOtherRepositoriesThatUpdateOrDeleteTheLedger() {
        assertThat(report(BatchRepositoryUpdatingLedger.class))
                .contains("rewriteLedger updates or deletes append-only stock_movement")
                .contains("purgeLedger updates or deletes append-only StockMovement");
    }

    @Test
    void immutableEntitiesMustBeListedAndHaveNoSetters() {
        JavaClasses classes = new ClassFileImporter().importClasses(StockMovement.class, UnlistedLog.class);
        String failure = ArchitectureRules.IMMUTABLE_ENTITIES_ARE_LISTED_AND_HAVE_NO_SETTERS
                .evaluate(classes)
                .getFailureReport()
                .toString();
        assertThat(failure).contains("UnlistedLog (table 'unlisted_log') is not in APPEND_ONLY_TABLES");
        assertThat(failure).contains("has setter setValue");
        assertThat(failure).doesNotContain("LedgerRuleSelfTest$StockMovement");
    }

    private static String report(Class<?>... repositories) {
        EvaluationResult result = evaluate(repositories);
        assertThat(result.hasViolation()).isTrue();
        return result.getFailureReport().toString();
    }

    private static EvaluationResult evaluate(Class<?>... repositories) {
        JavaClasses classes = new ClassFileImporter().importClasses(repositories);
        return ArchitectureRules.APPEND_ONLY_TABLES_HAVE_NO_UPDATE_OR_DELETE_PATHS.evaluate(classes);
    }
}

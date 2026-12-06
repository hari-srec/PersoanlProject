package com.bakeflow.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** BaseEntity: audit columns are filled automatically and @Version increments on update. */
@IntegrationTest
class BaseEntityAuditingIT {

    @Autowired
    TestWidgetRepository repository;

    @Test
    void fillsAuditColumnsOnCreateAndUpdate() {
        TestWidget created = repository.saveAndFlush(new TestWidget("croissant"));

        assertThat(created.getId()).isNotNull();
        assertThat(created.getCreatedAt()).isNotNull();
        assertThat(created.getUpdatedAt()).isNotNull();
        assertThat(created.getCreatedBy()).isEqualTo("SYSTEM");
        assertThat(created.getUpdatedBy()).isEqualTo("SYSTEM");
        assertThat(created.getVersion()).isZero();

        created.rename("pain au chocolat");
        TestWidget updated = repository.saveAndFlush(created);

        assertThat(updated.getVersion()).isEqualTo(1L);
        assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(updated.getCreatedAt());
        assertThat(updated.getCreatedAt()).isEqualTo(created.getCreatedAt());
    }
}

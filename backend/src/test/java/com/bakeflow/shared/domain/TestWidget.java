package com.bakeflow.shared.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** TEST ONLY: minimal entity (table created by db/testmigration) to verify {@link BaseEntity} auditing. */
@Entity
@Table(name = "test_widget")
public class TestWidget extends BaseEntity {

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    protected TestWidget() {}

    public TestWidget(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void rename(String newName) {
        this.name = newName;
    }
}

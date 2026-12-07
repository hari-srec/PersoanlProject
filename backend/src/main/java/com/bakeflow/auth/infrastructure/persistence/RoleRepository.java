package com.bakeflow.auth.infrastructure.persistence;

import com.bakeflow.auth.domain.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Read-only access to the role reference table. */
public interface RoleRepository extends Repository<Role, Long> {

    Optional<Role> findByCode(String code);

    @Query("select distinct r from Role r left join fetch r.permissions order by r.displayOrder")
    List<Role> findAllWithPermissions();
}

package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.domain.Permission;
import com.bakeflow.auth.domain.Role;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Role → permission codes, loaded once at start-up (ADR-036). Roles and grants are reference data that change only
 * with a migration, i.e. with a deployment, so no per-request database query is needed.
 */
@Component
public class RolePermissionCache {

    private static final Logger log = LoggerFactory.getLogger(RolePermissionCache.class);

    private final Map<String, Set<String>> permissionsByRole;

    @Autowired // the private constructor below is for tests only
    public RolePermissionCache(RoleRepository roleRepository) {
        this(load(roleRepository));
        log.info("Loaded permissions for {} roles", permissionsByRole.size());
    }

    private RolePermissionCache(Map<String, Set<String>> grants) {
        Map<String, Set<String>> copy = new LinkedHashMap<>();
        grants.forEach((role, codes) -> copy.put(role, Set.copyOf(codes)));
        this.permissionsByRole = Map.copyOf(copy);
    }

    /** Fixed grants, for web-layer tests that run without a database. */
    public static RolePermissionCache of(Map<String, Set<String>> grants) {
        return new RolePermissionCache(grants);
    }

    private static Map<String, Set<String>> load(RoleRepository roleRepository) {
        Map<String, Set<String>> loaded = new LinkedHashMap<>();
        for (Role role : roleRepository.findAllWithPermissions()) {
            Set<String> codes = role.getPermissions().stream()
                    .map(Permission::getCode)
                    .collect(Collectors.toCollection(TreeSet::new));
            loaded.put(role.getCode(), Set.copyOf(codes));
        }
        return loaded;
    }

    /** Permission codes of a role, or empty if the role does not exist. */
    public Optional<Set<String>> permissionsOf(String roleCode) {
        return Optional.ofNullable(permissionsByRole.get(roleCode));
    }

    public Set<String> roleCodes() {
        return permissionsByRole.keySet();
    }
}

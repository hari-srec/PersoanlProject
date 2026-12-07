package com.bakeflow.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import com.bakeflow.shared.domain.OrganizationOwned;
import com.bakeflow.shared.mapping.BakeFlowMapperConfig;
import com.bakeflow.shared.security.AuthenticatedOnly;
import com.bakeflow.shared.security.PublicEndpoint;
import com.bakeflow.shared.security.RequiresPermission;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.mapstruct.Mapper;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Architecture rules shared by ArchitectureTest and their self-tests. */
public final class ArchitectureRules {

    private static final List<Class<? extends Annotation>> ACCESS_ANNOTATIONS =
            List.of(PublicEndpoint.class, AuthenticatedOnly.class, RequiresPermission.class);

    /**
     * ADR-042: deny by default. Every endpoint method states its access rule with exactly one of
     * {@code @PublicEndpoint}, {@code @AuthenticatedOnly} or {@code @RequiresPermission}; a forgotten annotation fails
     * the build instead of silently allowing access.
     */
    public static final ArchRule EVERY_ENDPOINT_DECLARES_EXACTLY_ONE_ACCESS_RULE = methods()
            .that()
            .areDeclaredInClassesThat()
            .areAnnotatedWith(RestController.class)
            .and()
            .areMetaAnnotatedWith(RequestMapping.class)
            .should(haveExactlyOneAccessAnnotation())
            .because("every endpoint must declare who may call it (ADR-042)");

    /** Every MapStruct mapper uses the shared configuration (implementation name, Spring component, strict). */
    public static final ArchRule MAPPERS_USE_SHARED_CONFIG = classes()
            .that()
            .areAnnotatedWith(Mapper.class)
            .should(useConfig(BakeFlowMapperConfig.class))
            .allowEmptyShould(true)
            .because("ADR-022: generated mappers are Spring beans and fail the build on unmapped targets");

    /** Look-ups that ignore the organization (Spring Data CRUD/JPA method names). */
    static final Set<String> UNSCOPED_METHOD_NAMES = Set.of(
            "findById",
            "findAll",
            "findAllById",
            "existsById",
            "deleteById",
            "deleteAllById",
            "deleteAll",
            "deleteAllInBatch",
            "deleteAllByIdInBatch",
            "getById",
            "getOne",
            "getReferenceById",
            "count");

    /**
     * ADR-049: repositories of {@link OrganizationOwned} entities expose no unscoped look-ups. Inherited methods
     * count, so extending {@code CrudRepository} or {@code JpaRepository} fails; extend {@code Repository} and declare
     * organization-scoped methods such as {@code findByIdAndOrganizationId}.
     */
    public static final ArchRule ORGANIZATION_OWNED_REPOSITORIES_ARE_SCOPED = classes()
            .that()
            .areInterfaces()
            .and()
            .areAssignableTo(Repository.class)
            .should(notExposeUnscopedLookupsForOrganizationOwnedEntities())
            .allowEmptyShould(true)
            .because("every query of organization-owned data takes the organization ID (ADR-049)");

    private ArchitectureRules() {}

    private static ArchCondition<JavaClass> notExposeUnscopedLookupsForOrganizationOwnedEntities() {
        return new ArchCondition<>(
                "not expose " + new TreeSet<>(UNSCOPED_METHOD_NAMES) + " when the entity is OrganizationOwned") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                Class<?> repository = javaClass.reflect();
                Optional<Class<?>> entity = entityTypeOf(repository);
                if (entity.isEmpty() || !OrganizationOwned.class.isAssignableFrom(entity.get())) {
                    return;
                }
                Set<String> offending = new TreeSet<>();
                for (Method method : repository.getMethods()) {
                    if (UNSCOPED_METHOD_NAMES.contains(method.getName())) {
                        offending.add(method.getName());
                    }
                }
                if (!offending.isEmpty()) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass,
                            javaClass.getName() + " exposes unscoped " + offending + " for OrganizationOwned "
                                    + entity.get().getSimpleName()));
                }
            }
        };
    }

    /** The first type argument of the {@code Repository<T, ID>} hierarchy, searched through super-interfaces. */
    static Optional<Class<?>> entityTypeOf(Class<?> repository) {
        for (Type type : repository.getGenericInterfaces()) {
            if (type instanceof ParameterizedType parameterized
                    && parameterized.getRawType() instanceof Class<?> raw
                    && Repository.class.isAssignableFrom(raw)
                    && parameterized.getActualTypeArguments()[0] instanceof Class<?> entity) {
                return Optional.of(entity);
            }
            if (type instanceof Class<?> raw && Repository.class.isAssignableFrom(raw) && raw != Repository.class) {
                Optional<Class<?>> inherited = entityTypeOf(raw);
                if (inherited.isPresent()) {
                    return inherited;
                }
            }
        }
        return Optional.empty();
    }

    private static ArchCondition<JavaClass> useConfig(Class<?> config) {
        return new ArchCondition<>("use @Mapper(config = " + config.getSimpleName() + ".class)") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                Object value = javaClass.getAnnotationOfType(Mapper.class).config();
                if (!config.equals(value)) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass, javaClass.getName() + " does not use " + config.getSimpleName()));
                }
            }
        };
    }

    private static ArchCondition<JavaMethod> haveExactlyOneAccessAnnotation() {
        return new ArchCondition<>(
                "be annotated with exactly one of @PublicEndpoint, @AuthenticatedOnly, @RequiresPermission") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                long count = ACCESS_ANNOTATIONS.stream()
                        .filter(method::isAnnotatedWith)
                        .count();
                if (count != 1) {
                    events.add(SimpleConditionEvent.violated(
                            method, method.getFullName() + " has " + count + " access annotations (expected 1)"));
                }
            }
        };
    }
}

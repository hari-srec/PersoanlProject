package com.bakeflow.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import com.bakeflow.shared.domain.OrganizationOwned;
import com.bakeflow.shared.mapping.BakeFlowMapperConfig;
import com.bakeflow.shared.security.AuthenticatedOnly;
import com.bakeflow.shared.security.InactiveBranchAllowed;
import com.bakeflow.shared.security.PublicEndpoint;
import com.bakeflow.shared.security.RequiresBranchPermission;
import com.bakeflow.shared.security.RequiresBranchWritePermission;
import com.bakeflow.shared.security.RequiresPermission;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.lang.syntax.elements.GivenMethodsConjunction;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.mapstruct.Mapper;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/** Architecture rules shared by ArchitectureTest and their self-tests. */
public final class ArchitectureRules {

    private static final List<Class<? extends Annotation>> ACCESS_ANNOTATIONS = List.of(
            PublicEndpoint.class,
            AuthenticatedOnly.class,
            RequiresPermission.class,
            RequiresBranchPermission.class,
            RequiresBranchWritePermission.class);

    private static final Set<RequestMethod> READ_METHODS =
            Set.of(RequestMethod.GET, RequestMethod.HEAD, RequestMethod.OPTIONS);

    /**
     * ADR-048 rule 1: every endpoint with a {@code branchId} path variable is branch-scoped
     * ({@code @RequiresBranchPermission} or {@code @RequiresBranchWritePermission}); a plain {@code @RequiresPermission}
     * would skip the branch check.
     */
    public static final ArchRule BRANCH_ID_ENDPOINTS_ARE_BRANCH_SCOPED = endpoints()
            .should(new ArchCondition<>("be branch-scoped when they have a branchId path variable") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    Method m = method.reflect();
                    if (hasBranchIdPathVariable(m) && !isBranchScoped(m)) {
                        events.add(SimpleConditionEvent.violated(
                                method,
                                method.getFullName() + " has a branchId path variable but no branch annotation"));
                    }
                }
            })
            .because("a branchId from the URL must always be checked against the caller's branches (ADR-048)");

    /**
     * ADR-048 rule 2: writing endpoints with a {@code branchId} use {@code @RequiresBranchWritePermission} (branch must
     * be active), or {@code @RequiresBranchPermission} together with {@code @InactiveBranchAllowed}.
     */
    public static final ArchRule BRANCH_WRITES_USE_THE_WRITE_VARIANT = endpoints()
            .should(new ArchCondition<>("use the write variant for writes with a branchId") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    Method m = method.reflect();
                    if (!hasBranchIdPathVariable(m) || !isWrite(m)) {
                        return;
                    }
                    boolean ok = m.isAnnotationPresent(RequiresBranchWritePermission.class)
                            || (m.isAnnotationPresent(RequiresBranchPermission.class)
                                    && m.isAnnotationPresent(InactiveBranchAllowed.class));
                    if (!ok) {
                        events.add(SimpleConditionEvent.violated(
                                method,
                                method.getFullName() + " writes to a branch without @RequiresBranchWritePermission"));
                    }
                }
            })
            .because("writes to an inactive branch must be rejected with 409 (ADR-048)");

    /**
     * ADR-048 rule 3: a branch annotation needs a {@code @PathVariable branchId} (the interceptor reads the URI
     * variable, method security reads {@code #branchId}); without it the check could silently see {@code null}.
     */
    public static final ArchRule BRANCH_ANNOTATIONS_HAVE_A_BRANCH_ID = endpoints()
            .should(new ArchCondition<>("have a branchId path variable when branch-scoped") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    Method m = method.reflect();
                    if (isBranchScoped(m) && !hasBranchIdPathVariable(m)) {
                        events.add(SimpleConditionEvent.violated(
                                method, method.getFullName() + " is branch-scoped but has no @PathVariable branchId"));
                    }
                }
            })
            .because("the branch check needs the branchId of the request (ADR-048)");

    /** {@code @InactiveBranchAllowed} only makes sense on a writing endpoint with the read variant. */
    public static final ArchRule INACTIVE_BRANCH_ALLOWED_ONLY_ON_READ_VARIANT_WRITES = endpoints()
            .should(new ArchCondition<>("use @InactiveBranchAllowed only on writes with @RequiresBranchPermission") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    Method m = method.reflect();
                    if (m.isAnnotationPresent(InactiveBranchAllowed.class)
                            && !(isWrite(m) && m.isAnnotationPresent(RequiresBranchPermission.class))) {
                        events.add(SimpleConditionEvent.violated(
                                method, method.getFullName() + " misuses @InactiveBranchAllowed"));
                    }
                }
            })
            .because("the exception is only for writes such as reactivating a branch (ADR-048)");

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

    private static GivenMethodsConjunction endpoints() {
        return methods()
                .that()
                .areDeclaredInClassesThat()
                .areAnnotatedWith(RestController.class)
                .and()
                .areMetaAnnotatedWith(RequestMapping.class);
    }

    static boolean isBranchScoped(Method method) {
        return method.isAnnotationPresent(RequiresBranchPermission.class)
                || method.isAnnotationPresent(RequiresBranchWritePermission.class);
    }

    public static boolean hasBranchIdPathVariable(Method method) {
        for (Parameter parameter : method.getParameters()) {
            PathVariable pathVariable = parameter.getAnnotation(PathVariable.class);
            if (pathVariable == null) {
                continue;
            }
            String name = !pathVariable.value().isEmpty()
                    ? pathVariable.value()
                    : !pathVariable.name().isEmpty() ? pathVariable.name() : parameter.getName();
            if ("branchId".equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Any HTTP method other than GET/HEAD/OPTIONS, or no method restriction at all, counts as a write. */
    static boolean isWrite(Method method) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
        if (mapping == null || mapping.method().length == 0) {
            return true;
        }
        return Arrays.stream(mapping.method()).anyMatch(m -> !READ_METHODS.contains(m));
    }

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
                "be annotated with exactly one of @PublicEndpoint, @AuthenticatedOnly, @RequiresPermission,"
                        + " @RequiresBranchPermission, @RequiresBranchWritePermission") {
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

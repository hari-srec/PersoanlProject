package com.bakeflow.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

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
import java.util.List;
import org.mapstruct.Mapper;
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

    private ArchitectureRules() {}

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

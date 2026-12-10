package com.sterul.opencookbookapiserver.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.configurations.audit.NotAudited;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/** Every change the API offers reaches the audit log (docs/audit-log.md). */
@AnalyzeClasses(
        packages = "com.sterul.opencookbookapiserver",
        importOptions = ImportOption.DoNotIncludeTests.class)
class AuditArchitectureTest {

    private static final DescribedPredicate<JavaMethod> CHANGING = DescribedPredicate.describe(
            "map a POST, PUT, PATCH or DELETE",
            method -> method.isAnnotatedWith(PostMapping.class) || method.isAnnotatedWith(PutMapping.class)
                    || method.isAnnotatedWith(PatchMapping.class) || method.isAnnotatedWith(DeleteMapping.class));

    @ArchTest
    static final ArchRule changingEndpointsAreAudited = methods()
            .that(CHANGING)
            .should(declareEitherAuditedOrNotAudited())
            .because("a change that leaves no audit entry cannot be explained later");

    private static ArchCondition<JavaMethod> declareEitherAuditedOrNotAudited() {
        return new ArchCondition<>("be annotated with exactly one of @Audited and @NotAudited") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                var declared = method.isAnnotatedWith(Audited.class) != method.isAnnotatedWith(NotAudited.class);
                events.add(new SimpleConditionEvent(method, declared,
                        method.getFullName() + (declared ? " declares" : " does not declare") + " its audit"));
            }
        };
    }
}

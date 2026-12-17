package com.marketplace.order.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.lang.ArchRule;

/**
 * Clean Architecture layer rules, anchored to a base package so the same definitions protect
 * production code and can be exercised against isolated fixtures.
 *
 * <p>Rules are strict: a rule that matches no classes fails. Callers that must tolerate a layer that
 * does not exist yet opt in per rule with {@code allowEmptyShould(true)}.
 */
final class LayerRules {

    private static final String[] FRAMEWORK_PACKAGES = {"org.springframework..", "jakarta.persistence.."};

    private final String domain;
    private final String application;
    private final String adapters;

    LayerRules(String basePackage) {
        this.domain = basePackage + ".domain..";
        this.application = basePackage + ".application..";
        this.adapters = basePackage + ".adapters..";
    }

    ArchRule domainIndependentOfFrameworks() {
        return noClasses()
                .that().resideInAPackage(domain)
                .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORK_PACKAGES)
                .because("domain must not depend on Spring or JPA");
    }

    ArchRule applicationIndependentOfFrameworks() {
        return noClasses()
                .that().resideInAPackage(application)
                .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORK_PACKAGES)
                .because("application must not depend on Spring or JPA");
    }

    ArchRule domainDependsOnNothingOutward() {
        return noClasses()
                .that().resideInAPackage(domain)
                .should().dependOnClassesThat().resideInAnyPackage(application, adapters)
                .because("dependencies must point inward: domain must not depend on application or adapters");
    }

    ArchRule applicationDoesNotDependOnAdapters() {
        return noClasses()
                .that().resideInAPackage(application)
                .should().dependOnClassesThat().resideInAPackage(adapters)
                .because("dependencies must point inward: application must not depend on adapters");
    }
}

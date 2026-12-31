package com.marketplace.order.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.name;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.properties.HasName;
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
    private final String[] commands;
    private final String[] queries;
    private final DescribedPredicate<HasName> identifiersForQueries;

    LayerRules(String basePackage) {
        this.domain = basePackage + ".domain..";
        this.application = basePackage + ".application..";
        this.adapters = basePackage + ".adapters..";
        this.commands = new String[] {basePackage + ".application.command..",
                basePackage + ".adapters.out.persistence.command.."};
        this.queries = new String[] {basePackage + ".application.query..",
                basePackage + ".adapters.out.persistence.query.."};
        this.identifiersForQueries = name(basePackage + ".domain.OrderId")
                .or(name(basePackage + ".domain.BuyerId"))
                .or(name(basePackage + ".domain.CountryCode"));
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

    ArchRule commandsDoNotDependOnQueries() {
        return noClasses()
                .that().resideInAnyPackage(commands)
                .should().dependOnClassesThat().resideInAnyPackage(queries)
                .because("commands and queries change for different reasons: commands must not depend on queries");
    }

    ArchRule queriesDoNotDependOnCommands() {
        return noClasses()
                .that().resideInAnyPackage(queries)
                .should().dependOnClassesThat().resideInAnyPackage(commands)
                .because("commands and queries change for different reasons: queries must not depend on commands");
    }

    ArchRule queriesUseOnlyIdentifiersFromDomain() {
        return noClasses()
                .that().resideInAnyPackage(queries)
                .should().dependOnClassesThat(resideInAPackage(domain).and(not(identifiersForQueries)))
                .because("queries have their own read models: from domain they may use only"
                        + " OrderId, BuyerId and CountryCode");
    }
}

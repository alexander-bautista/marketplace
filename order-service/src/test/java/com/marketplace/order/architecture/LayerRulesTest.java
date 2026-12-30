package com.marketplace.order.architecture;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class LayerRulesTest {

    private static final String FIXTURES = "com.marketplace.order.architecture.fixture.";

    @Test
    void conformingLayersPassEveryRule() {
        String base = FIXTURES + "valid";
        LayerRules rules = new LayerRules(base);
        JavaClasses classes = importFrom(base);

        List.of(rules.domainIndependentOfFrameworks(), rules.applicationIndependentOfFrameworks(),
                        rules.domainDependsOnNothingOutward(), rules.applicationDoesNotDependOnAdapters(),
                        rules.queriesDoNotDependOnCommands(), rules.commandsDoNotDependOnQueries(),
                        rules.queriesUseOnlyIdentifiersFromDomain())
                .forEach(rule -> assertThatCode(() -> rule.check(classes))
                        .as(rule.getDescription())
                        .doesNotThrowAnyException());
    }

    @Test
    void domainUsingSpringFails() {
        assertViolation("springindomain", LayerRules::domainIndependentOfFrameworks,
                ".domain.SpringAwareOrder", "org.springframework.util.Assert");
    }

    @Test
    void domainUsingJpaFails() {
        assertViolation("jpaindomain", LayerRules::domainIndependentOfFrameworks,
                ".domain.PersistentOrder", "jakarta.persistence.EntityManager");
    }

    @Test
    void applicationUsingSpringFails() {
        assertViolation("springinapplication", LayerRules::applicationIndependentOfFrameworks,
                ".application.SpringAwarePlaceOrder", "org.springframework.util.Assert");
    }

    @Test
    void domainDependingOnApplicationOrAdaptersFails() {
        assertViolation("domaintoapplication", LayerRules::domainDependsOnNothingOutward,
                ".domain.OutwardLookingOrder", ".application.PlaceOrder", ".adapters.OrderController");
    }

    @Test
    void applicationDependingOnAdaptersFails() {
        assertViolation("applicationtoadapter", LayerRules::applicationDoesNotDependOnAdapters,
                ".application.AdapterCoupledPlaceOrder", ".adapters.OrderJpaRepository");
    }

    @Test
    void queryDependingOnCommandFails() {
        assertViolation("querytocommand", LayerRules::queriesDoNotDependOnCommands,
                ".application.query.CommandCoupledFindOrder", ".application.command.PlaceOrder",
                ".adapters.out.persistence.query.EntityCoupledOrderQueries",
                ".adapters.out.persistence.command.OrderEntity");
    }

    @Test
    void commandDependingOnQueryFails() {
        assertViolation("commandtoquery", LayerRules::commandsDoNotDependOnQueries,
                ".application.command.QueryCoupledPlaceOrder", ".application.query.FindOrder",
                ".adapters.out.persistence.command.QueryCoupledOrderRepository",
                ".adapters.out.persistence.query.SqlOrderQueries");
    }

    @Test
    void queryDependingOnAggregateFails() {
        assertViolation("querytodomainmodel", LayerRules::queriesUseOnlyIdentifiersFromDomain,
                ".application.query.AggregateLoadingFindOrder",
                ".adapters.out.persistence.query.AggregateLoadingOrderQueries", ".domain.Order");
    }

    @Test
    void strictRuleMatchingNoClassesFails() {
        String misspelledBase = "com.marketplace.ordr";

        assertThatThrownBy(() -> new LayerRules(misspelledBase).domainIndependentOfFrameworks()
                        .check(importFrom(misspelledBase)))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("failed to check any classes");
    }

    private static void assertViolation(String fixture, Function<LayerRules, ArchRule> rule, String... expectedInMessage) {
        String base = FIXTURES + fixture;
        String[] expected = Arrays.stream(expectedInMessage)
                .map(text -> text.startsWith(".") ? base + text : text)
                .toArray(String[]::new);

        assertThatThrownBy(() -> rule.apply(new LayerRules(base)).check(importFrom(base)))
                .isInstanceOf(AssertionError.class)
                .hasMessageContainingAll(expected);
    }

    private static JavaClasses importFrom(String basePackage) {
        return new ClassFileImporter().importPackages(basePackage);
    }
}

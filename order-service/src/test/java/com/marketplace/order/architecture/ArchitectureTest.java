package com.marketplace.order.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Enforces the Clean Architecture layer rules on production code. Test classes, including the
 * fixtures under {@code architecture.fixture}, are excluded.
 *
 * <p>Rules are strict: a rule that matches no classes fails, so a misspelled or moved package cannot
 * silently disable a check.
 */
@AnalyzeClasses(packages = "com.marketplace.order", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final LayerRules RULES = new LayerRules("com.marketplace.order");

    @ArchTest
    static final ArchRule domainIndependentOfFrameworks =
            RULES.domainIndependentOfFrameworks();

    @ArchTest
    static final ArchRule applicationIndependentOfFrameworks =
            RULES.applicationIndependentOfFrameworks();

    @ArchTest
    static final ArchRule domainDependsOnNothingOutward =
            RULES.domainDependsOnNothingOutward();

    @ArchTest
    static final ArchRule applicationDoesNotDependOnAdapters =
            RULES.applicationDoesNotDependOnAdapters();

    @ArchTest
    static final ArchRule commandsDoNotDependOnQueries =
            RULES.commandsDoNotDependOnQueries();

    @ArchTest
    static final ArchRule queriesDoNotDependOnCommands =
            RULES.queriesDoNotDependOnCommands();

    @ArchTest
    static final ArchRule queriesUseOnlyIdentifiersFromDomain =
            RULES.queriesUseOnlyIdentifiersFromDomain();
}

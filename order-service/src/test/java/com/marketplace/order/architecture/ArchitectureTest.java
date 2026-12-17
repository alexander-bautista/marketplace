package com.marketplace.order.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Enforces the Clean Architecture layer rules on production code. Test classes, including the
 * fixtures under {@code architecture.fixture}, are excluded.
 *
 * <p>Each rule opts into {@code allowEmptyShould(true)} individually because the domain and
 * application layers do not exist yet. Tolerance is never enabled globally, so any other rule that
 * matches no classes (for example, a misspelled package) still fails.
 */
@AnalyzeClasses(packages = "com.marketplace.order", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final LayerRules RULES = new LayerRules("com.marketplace.order");

    // TODO(create-order): remove allowEmptyShould
    @ArchTest
    static final ArchRule domainIndependentOfFrameworks =
            RULES.domainIndependentOfFrameworks().allowEmptyShould(true);

    // TODO(create-order): remove allowEmptyShould
    @ArchTest
    static final ArchRule applicationIndependentOfFrameworks =
            RULES.applicationIndependentOfFrameworks().allowEmptyShould(true);

    // TODO(create-order): remove allowEmptyShould
    @ArchTest
    static final ArchRule domainDependsOnNothingOutward =
            RULES.domainDependsOnNothingOutward().allowEmptyShould(true);

    // TODO(create-order): remove allowEmptyShould
    @ArchTest
    static final ArchRule applicationDoesNotDependOnAdapters =
            RULES.applicationDoesNotDependOnAdapters().allowEmptyShould(true);
}

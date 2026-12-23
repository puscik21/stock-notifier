package io.github.puscik21.stock_notifier;

import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "io.github.puscik21.stock_notifier", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTests {

    @ArchTest
    static final ArchRule notificationPackagesShouldBeFreeOfCycles = slices()
            .matching("io.github.puscik21.stock_notifier.notification.(*)..")
            .should()
            .beFreeOfCycles();
}

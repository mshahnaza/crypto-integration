package com.cryptopay;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Executable version of the hexagonal architecture: dependencies point inwards only,
 * adapters -> application -> ports -> domain. A violation fails the build.
 */
@AnalyzeClasses(packages = "com.cryptopay", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule layersPointInwards = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Domain")
            .definedBy("..domain..")
            .layer("Port")
            .definedBy("..port..")
            .layer("Application")
            .definedBy("..application..")
            .layer("Adapter")
            .definedBy("..adapter..")
            .whereLayer("Adapter")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Application")
            .mayOnlyBeAccessedByLayers("Adapter")
            .whereLayer("Port")
            .mayOnlyBeAccessedByLayers("Application", "Adapter")
            .whereLayer("Domain")
            .mayOnlyBeAccessedByLayers("Port", "Application", "Adapter");

    @ArchTest
    static final ArchRule domainIsPlainJava = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..",
                    "jakarta..",
                    "org.hibernate..",
                    "com.fasterxml..",
                    "java.sql..",
                    "java.net.http..",
                    "org.slf4j..")
            .because("business rules must not depend on frameworks, the database or HTTP");

    @ArchTest
    static final ArchRule useCasesUseOnlyPortsForIo = noClasses()
            .that()
            .resideInAPackage("..application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework.jdbc..",
                    "org.springframework.dao..",
                    "org.springframework.web..",
                    "org.springframework.http..",
                    "jakarta.servlet..",
                    "java.sql..",
                    "com.fasterxml..")
            .because("use cases reach the database, wallet and HTTP only through port interfaces");

    @ArchTest
    static final ArchRule portsAreInterfacesOrValues = classes()
            .that()
            .resideInAPackage("..port..")
            .and()
            .haveNameMatching(".*(Gateway|Repository|Provider|Registry|Publisher)")
            .should()
            .beInterfaces()
            .because("ports are contracts; implementations live in adapters");

    @ArchTest
    static final ArchRule adaptersDoNotCallEachOther = noClasses()
            .that()
            .resideInAPackage("..wallet.adapter..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..payment.adapter..", "..client.adapter..", "..merchant.adapter..");

    @ArchTest
    static final ArchRule noCyclesBetweenFeatures =
            slices().matching("com.cryptopay.(*)..").should().beFreeOfCycles();
}

package com.cryptopay;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Executable version of the layered architecture: controller -> service -> repository / provider.
 * A violation fails the build.
 */
@AnalyzeClasses(packages = "com.cryptopay", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    /** Wiring code (Spring config, servlet filters, timers) may reach any layer. */
    private static final DescribedPredicate<JavaClass> WIRING =
            resideInAnyPackage("..config..", "..security..", "..scheduler..");

    @ArchTest
    static final ArchRule layersAreRespected = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Controller")
            .definedBy("..controller..")
            .layer("Service")
            .definedBy("..service..")
            .layer("Repository")
            .definedBy("..db.repository..")
            .layer("Provider")
            .definedBy("..provider..")
            .layer("Mapper")
            .definedBy("..mapper..")
            .whereLayer("Controller")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Service")
            .mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Repository")
            .mayOnlyBeAccessedByLayers("Service", "Provider")
            .whereLayer("Provider")
            .mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Mapper")
            .mayOnlyBeAccessedByLayers("Service")
            .ignoreDependency(WIRING, DescribedPredicate.alwaysTrue());

    @ArchTest
    static final ArchRule controllersUseOnlyServicesAndDtos = noClasses()
            .that()
            .resideInAPackage("..controller..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..db.entity..", "..db.repository..", "..provider..")
            .because("controllers are thin: they call services and return DTOs, never entities");

    @ArchTest
    static final ArchRule servicesDependOnProviderInterfacesOnly = noClasses()
            .that()
            .resideInAPackage("..service..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "..provider.bitcoin..", "..provider.mock..", "..provider.http..", "..provider.resilience..")
            .because("business logic must not know which wallet or client-data service is used (DIP)");

    @ArchTest
    static final ArchRule serviceContractsAreInterfaces = classes()
            .that()
            .resideInAPackage("com.cryptopay.service")
            .and()
            .haveSimpleNameEndingWith("Service")
            .should()
            .beInterfaces();

    @ArchTest
    static final ArchRule serviceImplementationsImplementAContract = classes()
            .that()
            .resideInAPackage("..service.impl..")
            .and()
            .haveSimpleNameEndingWith("ServiceImpl")
            .should()
            .implement(DescribedPredicate.describe(
                    "a service interface", c -> c.getPackageName().equals("com.cryptopay.service") && c.isInterface()));

    @ArchTest
    static final ArchRule providerContractsAreInterfaces = classes()
            .that()
            .resideInAPackage("com.cryptopay.provider")
            .should()
            .beInterfaces()
            .because("providers are contracts; implementations live in sub-packages");

    @ArchTest
    static final ArchRule dtosDoNotExposeEntities = noClasses()
            .that()
            .resideInAPackage("..dto..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..db.entity..", "..db.repository..");

    @ArchTest
    static final ArchRule noFieldInjection = noFields()
            .should()
            .beAnnotatedWith(Autowired.class)
            .because("dependencies come through the constructor (@RequiredArgsConstructor)");
}

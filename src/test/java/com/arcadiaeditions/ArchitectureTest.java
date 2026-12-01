// formatter:off
package com.arcadiaeditions;

import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.library.Architectures;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.arcadiaeditions", importOptions = DoNotIncludeTests.class)
public class ArchitectureTest {

    /**
     * Validates that dependencies between layers respect hexagonal/onion/clean architecture.
     * The rule applies to the hexagonal module {@code com.arcadiaeditions.orders.checkout}.
     * Other bounded contexts use other layouts. {@code com.arcadiaeditions.common} is shared kernel
     * and sits outside this module, so a dependency on it is not a layer violation.
     *
     * <ul>
     * <li>Domain: has no dependencies on other layers.</li>
     * <li>Inbound/Outbound Interfaces: has dependencies only on Domain layer.</li>
     * <li>Application: has dependencies only on Inbound/Outbound Interfaces and Domain layer.</li>
     * <li>Infrastructure: has dependencies only on Outbound Interfaces and Domain layer.</li>
     * <li>Adapters: has dependencies only on Inbound Interfaces and Domain layer.</li>
     * </ul>
     */
    @ArchTest
    public static final ArchRule respectsLayersForHexagonalArchitecture = Architectures.layeredArchitecture()
        .consideringOnlyDependenciesInAnyPackage("com.arcadiaeditions.orders.checkout..")
        .layer("Any").definedBy("..")
        .optionalLayer("Config").definedBy("..config..")
        .layer("Core").definedBy("..core..")
        .layer("Domain").definedBy("..core.domain..")
        .optionalLayer("Models").definedBy("..core.domain..", "..core.inbound.dtos..")
        .optionalLayer("SearchModel").definedBy("..core.domain.search..")
        .optionalLayer("InfrastructureSearch").definedBy("..core.outbound.search..")
        .layer("CoreApplication").definedBy("..core.application..")
        .layer("CoreInbound").definedBy("..core.inbound")
        .layer("CoreOutbound").definedBy("..core.outbound..")
        .optionalLayer("Infrastructure").definedBy("..infrastructure..")
        .optionalLayer("Adapters").definedBy("..adapters..")
        .optionalLayer("Utils").definedBy("..utils..")

        .whereLayer("Utils").mayOnlyBeAccessedByLayers("Any")
        .whereLayer("Config").mayNotBeAccessedByAnyLayer()
        .whereLayer("CoreApplication").mayNotBeAccessedByAnyLayer()
        .whereLayer("CoreApplication").mayOnlyAccessLayers("Utils", "Core", "CoreInbound", "CoreOutbound", "Domain")
        .whereLayer("Infrastructure").mayOnlyBeAccessedByLayers("Config", "Core")
        .whereLayer("Infrastructure").mayOnlyAccessLayers("CoreOutbound", "Models", "Utils")
        .whereLayer("CoreInbound").mayOnlyAccessLayers("Models")
        .whereLayer("CoreInbound").mayOnlyBeAccessedByLayers("CoreApplication", "Adapters")
        .whereLayer("CoreOutbound").mayOnlyAccessLayers("Models")
        .whereLayer("CoreOutbound").mayOnlyBeAccessedByLayers("CoreApplication", "Infrastructure", "InfrastructureSearch")
        .whereLayer("Domain").mayOnlyAccessLayers("Domain")
        .whereLayer("SearchModel").mayOnlyAccessLayers("Domain")

        .ignoreDependency(JavaClass.Predicates.resideInAPackage("..config.."), DescribedPredicate.alwaysTrue())
        // AsyncAPI message DTOs are the contract shared by the producer port and the command consumer adapter
        .ignoreDependency(JavaClass.Predicates.resideInAPackage("..adapters.."),
                JavaClass.Predicates.resideInAPackage("com.arcadiaeditions.orders.checkout.core.outbound.events.dtos.."));

    /**
     * Validates that dependencies go from the outer layers to the inner layers, and not the other way around.
     * Same scope as the hexagonal rule: {@code com.arcadiaeditions.orders.checkout}. Other contexts listen to
     * this module's domain events; that dependency is outside this onion.
     *
     * See: https://www.archunit.org/userguide/html/000_Index.html#_onion_architecture
     */
    @ArchTest
    public static final ArchRule respectsOnionArchitecture = Architectures.onionArchitecture()
        .withOptionalLayers(true)
        .domainModels("com.arcadiaeditions.orders.checkout.core.domain..")
        .domainServices("com.arcadiaeditions.orders.checkout.core.inbound..",
                "com.arcadiaeditions.orders.checkout.core.outbound..")
        .applicationServices("com.arcadiaeditions.orders.checkout.core.application..")
        .adapter("inbound", "com.arcadiaeditions.orders.checkout.adapters.(*)..")
        .adapter("outbound", "com.arcadiaeditions.orders.checkout.infrastructure.(*)..")

        .ignoreDependency(JavaClass.Predicates.resideInAPackage("..config.."), DescribedPredicate.alwaysTrue())
        // OnionArchitecture checks every dependent on the classpath (consideringAllDependencies).
        // Origins outside the hexagonal module are other contexts and the shared kernel.
        .ignoreDependency(JavaClass.Predicates.resideOutsideOfPackage("com.arcadiaeditions.orders.checkout.."),
                DescribedPredicate.alwaysTrue());

    /**
     * Core of the hexagonal module is framework-light: messaging and HTTP stay in adapters/infrastructure.
     */
    @ArchTest
    public static final ArchRule coreDoesNotDependOnMessagingOrHttp = noClasses()
        .that().resideInAPackage("com.arcadiaeditions.orders.checkout.core..")
        .should().dependOnClassesThat().resideInAnyPackage(
                "io.smallrye.reactive.messaging..",
                "org.eclipse.microprofile.reactive.messaging..",
                "org.apache.kafka..",
                "jakarta.ws.rs..",
                "org.jboss.resteasy..");
}

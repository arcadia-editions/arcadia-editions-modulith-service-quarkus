// formatter:off
package com.arcadiaeditions;

import com.arcadiaeditions.orders.checkout.ForbiddenCrossModuleDependency;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaPackage;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.EvaluationResult;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A class of one bounded context may depend on another only through that context's service
 * interface, its dtos, and its domain events. Those are the {@code @calls} and {@code @listener}
 * surfaces of the ZDLs: {@code orders.checkout} calls {@code InventoryService};
 * {@code catalog.inventory} calls {@code PaymentsProcessingService}; listeners consume other
 * modules' domain events and their mappers map those events.
 *
 * <p>{@code com.arcadiaeditions.common} is shared kernel, not a module.
 *
 * <p>Layouts differ. The published surface of each module is:
 * <ul>
 * <li>{@code catalog.inventory} (layered): {@code service} interfaces, {@code service.dtos}, {@code domain.events}</li>
 * <li>{@code catalog.products} (simple): the root {@code *Service} interface, {@code dtos}, {@code domain.events}</li>
 * <li>{@code fulfillment.shipping} (simple): the root {@code *Service} interface, {@code dtos}, {@code domain.events}</li>
 * <li>{@code notifications.consumer} (layered): {@code service} interfaces, {@code service.dtos}, {@code domain.events}</li>
 * <li>{@code orders.checkout} (hexagonal): {@code core.inbound} interfaces, {@code core.inbound.dtos}, {@code core.domain.events}</li>
 * <li>{@code payments.processing} (hexagonal): {@code application.port.driving} interfaces, {@code application.port.driving.dto}, {@code domain.event}</li>
 * </ul>
 *
 * An enum is part of that contract when a class in the dto package or the domain-event package of
 * the same module names it as a field type. That set is read from the imported classes. It is not
 * a list of names, and it does not open the rest of the other module's domain package.
 *
 * Never another module's repository, {@code *Impl}, mapper, config, adapter or other domain class.
 * A listener mapper may read another module's event, because that event is a published target.
 */
@AnalyzeClasses(packages = "com.arcadiaeditions", importOptions = DoNotIncludeTests.class)
public class ModuleBoundariesTest {

    static final String[] MODULES = {
        "com.arcadiaeditions.catalog.inventory",
        "com.arcadiaeditions.catalog.products",
        "com.arcadiaeditions.fulfillment.shipping",
        "com.arcadiaeditions.notifications.consumer",
        "com.arcadiaeditions.orders.checkout",
        "com.arcadiaeditions.payments.processing"
    };

    /**
     * Cross-module dependencies stay on the other module's service interface, its dtos, its domain events,
     * and enums those dtos or events name as a field type.
     */
    @ArchTest
    public static final ArchRule modulesDependOnEachOtherOnlyThroughServiceApiAndDomainEvents = classes()
        .that(DescribedPredicate.describe("reside in a bounded context",
                (JavaClass type) -> moduleOf(type.getPackageName()) != null))
        .should(onlyThroughPublishedApi());

    /**
     * Same rule, over a test fixture that names another module's repository, {@code *Impl} and a domain
     * class. Those stay violations. The service interface on the same fixture does not.
     */
    @Test
    void forbiddenCrossModuleDependenciesAreViolations() {
        JavaClasses classes = new ClassFileImporter().importClasses(ForbiddenCrossModuleDependency.class);
        EvaluationResult result = modulesDependOnEachOtherOnlyThroughServiceApiAndDomainEvents.evaluate(classes);
        List<String> violations = result.getFailureReport().getDetails().stream()
                .filter(line -> line.contains(ForbiddenCrossModuleDependency.class.getName()))
                .toList();
        String report = String.join("\n", violations);
        assertTrue(result.hasViolation(), report);
        assertTrue(violations.stream().anyMatch(line -> line.contains("StockReservationRepository")), report);
        assertTrue(violations.stream().anyMatch(line -> line.contains("InventoryServiceImpl")), report);
        assertTrue(violations.stream().anyMatch(line -> line.contains("domain.StockReservation,")), report);
        assertTrue(violations.stream().noneMatch(line -> line.contains("service.InventoryService,")), report);
    }

    private static ArchCondition<JavaClass> onlyThroughPublishedApi() {
        return new ArchCondition<JavaClass>(
                "only depend on another module through its service interface, its dtos, its domain events"
                        + " and enums those name as a field type") {
            @Override
            public void check(JavaClass origin, ConditionEvents events) {
                String originModule = moduleOf(origin.getPackageName());
                if (originModule == null) {
                    return;
                }
                for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                    JavaClass target = dependency.getTargetClass();
                    String targetPackage = target.getPackageName();
                    String targetModule = moduleOf(targetPackage);
                    if (targetModule == null || targetModule.equals(originModule)) {
                        continue;
                    }
                    if (!isPublishedApi(targetModule, target)) {
                        events.add(SimpleConditionEvent.violated(origin, origin.getName()
                                + " depends on " + target.getName()
                                + ", outside " + targetModule
                                + " service interface, dtos, domain events and their field enums ("
                                + dependency.getDescription() + ")"));
                    }
                }
            }
        };
    }

    /**
     * Service interface of the module, the dto package next to it, its domain events,
     * or an enum a class in those packages names as a field type.
     * Repositories, implementations, mappers, config, adapters and other domain classes are not published.
     */
    static boolean isPublishedApi(String module, JavaClass target) {
        if (target == null || target.getPackageName() == null) {
            return false;
        }
        if (isForbiddenTarget(target)) {
            return false;
        }
        return isServiceInterface(module, target)
                || isDto(module, target.getPackageName())
                || isDomainEvent(module, target.getPackageName())
                || ENUM_FIELD_OF_PUBLISHED_CONTRACT.test(target);
    }

    /**
     * Enum referenced as a field type by a dto or a domain event of the same module.
     * Walks the imported dto and event classes. Does not name the enums.
     */
    static final DescribedPredicate<JavaClass> ENUM_FIELD_OF_PUBLISHED_CONTRACT = new DescribedPredicate<>(
            "enum referenced as a field type by a dto or domain event of the same module") {
        @Override
        public boolean test(JavaClass target) {
            if (!target.isEnum()) {
                return false;
            }
            String module = moduleOf(target.getPackageName());
            if (module == null) {
                return false;
            }
            JavaPackage modulePackage = modulePackageOf(target, module);
            if (modulePackage == null) {
                return false;
            }
            for (JavaClass owner : modulePackage.getClassesInPackageTree()) {
                String pkg = owner.getPackageName();
                if (!isDto(module, pkg) && !isDomainEvent(module, pkg)) {
                    continue;
                }
                for (JavaField field : owner.getFields()) {
                    for (JavaClass involved : field.getAllInvolvedRawTypes()) {
                        if (involved.getName().equals(target.getName())) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
    };

    private static JavaPackage modulePackageOf(JavaClass type, String module) {
        JavaPackage pkg = type.getPackage();
        while (pkg != null && !module.equals(pkg.getName())) {
            pkg = pkg.getParent().orElse(null);
        }
        return pkg;
    }

    static boolean isServiceInterface(String module, JavaClass target) {
        if (!target.isInterface()) {
            return false;
        }
        String name = target.getSimpleName();
        if (!name.endsWith("Service")) {
            return false;
        }
        String pkg = target.getPackageName();
        return pkg.equals(module)
                || pkg.equals(module + ".service")
                || pkg.equals(module + ".core.inbound")
                || pkg.equals(module + ".application.port.driving");
    }

    static boolean isDto(String module, String pkg) {
        return inPackage(pkg, module + ".service.dtos")
                || inPackage(pkg, module + ".dtos")
                || inPackage(pkg, module + ".core.inbound.dtos")
                || inPackage(pkg, module + ".application.port.driving.dto");
    }

    static boolean isDomainEvent(String module, String pkg) {
        return inPackage(pkg, module + ".domain.events")
                || inPackage(pkg, module + ".domain.event")
                || inPackage(pkg, module + ".core.domain.events");
    }

    /** Repository, implementation, mapper, config, adapter, infrastructure. Not a published surface. */
    static boolean isForbiddenTarget(JavaClass target) {
        String name = target.getSimpleName();
        String pkg = target.getPackageName();
        if (name.endsWith("Impl") || name.endsWith("Repository") || name.contains("Mapper")) {
            return true;
        }
        return containsPackage(pkg, "repository")
                || containsPackage(pkg, "mappers")
                || containsPackage(pkg, "mapper")
                || containsPackage(pkg, "config")
                || containsPackage(pkg, "adapters")
                || containsPackage(pkg, "adapter")
                || containsPackage(pkg, "infrastructure")
                || containsPackage(pkg, "impl");
    }

    static String moduleOf(String packageName) {
        if (packageName == null) {
            return null;
        }
        for (String module : MODULES) {
            if (packageName.equals(module) || packageName.startsWith(module + ".")) {
                return module;
            }
        }
        return null;
    }

    private static boolean inPackage(String pkg, String root) {
        return pkg.equals(root) || pkg.startsWith(root + ".");
    }

    /** A package segment, so {@code domain.events} is not read as {@code domain.event}. */
    private static boolean containsPackage(String pkg, String segment) {
        return pkg.equals(segment) || pkg.endsWith("." + segment) || pkg.contains("." + segment + ".");
    }
}

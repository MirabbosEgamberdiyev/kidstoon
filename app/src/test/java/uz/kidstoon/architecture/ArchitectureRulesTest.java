package uz.kidstoon.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Repository;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ArchitectureRulesTest {

    private static JavaClasses importedClasses;

    @BeforeAll
    static void setUp() {
        importedClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("uz.kidstoon");
    }

    @Test
    @DisplayName("Domain entities and state machine must not depend on Web / Controller layer")
    void domainMustNotDependOnWebControllers() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAPackage("..api.controller..")
                .because("Domain layer must remain clean and agnostic of web delivery layer")
                .check(importedClasses);
    }

    @Test
    @DisplayName("Controllers must reside in uz.kidstoon.api.controller and have Controller or RestController annotation")
    void controllersMustBeAnnotatedAndResideInControllerPackage() {
        classes()
                .that().haveSimpleNameEndingWith("Controller")
                .should().resideInAPackage("..api.controller..")
                .andShould().beAnnotatedWith(RestController.class)
                .because("All REST endpoints must reside in the API controller package")
                .check(importedClasses);
    }

    @Test
    @DisplayName("Repositories must reside in uz.kidstoon.domain.repository")
    void repositoriesMustResideInDomainRepositoryPackage() {
        classes()
                .that().haveSimpleNameEndingWith("Repository")
                .should().resideInAPackage("..domain.repository..")
                .because("All database repositories must reside in domain.repository")
                .check(importedClasses);
    }

    @Test
    @DisplayName("Common error catalogue must not depend on application or pipeline workers")
    void commonModuleMustNotDependOnPipelineWorkers() {
        noClasses()
                .that().resideInAPackage("..common.error..")
                .should().dependOnClassesThat().resideInAPackage("..pipeline..")
                .because("Common error catalogue must be foundational and independent")
                .check(importedClasses);
    }
}

package com.triageai;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameEndingWith;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.time.Instant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Checks the package rules of {@code docs/architecture.md}.
 *
 * <p>Rules allow an empty match, because some packages only appear with a later spec.
 */
class ArchitectureTest {

  private static JavaClasses production;

  @BeforeAll
  static void importClasses() {
    production =
        new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages("com.triageai");
  }

  @Test
  void sharedDoesNotDependOnAnyFeature() {
    noClasses()
        .that()
        .resideInAPackage("com.triageai.shared..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "com.triageai.user..",
            "com.triageai.incident..",
            "com.triageai.triage..",
            "com.triageai.dashboard..")
        .check(production);
  }

  @Test
  void userDoesNotDependOnOtherFeatures() {
    noClasses()
        .that()
        .resideInAPackage("com.triageai.user..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "com.triageai.incident..", "com.triageai.triage..", "com.triageai.dashboard..")
        .allowEmptyShould(true)
        .check(production);
  }

  @Test
  void packagesHaveNoCycles() {
    slices()
        .matching("com.triageai.(*)..")
        .should()
        .beFreeOfCycles()
        .allowEmptyShould(true)
        .check(production);
  }

  @Test
  void onlyTheAiPackageKnowsSpringAi() {
    noClasses()
        .that()
        .resideOutsideOfPackage("com.triageai.triage.ai..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("org.springframework.ai..")
        .check(production);
  }

  @Test
  void controllersUseServicesAndNeverRepositoriesOrEntities() {
    noClasses()
        .that()
        .haveSimpleNameEndingWith("Controller")
        .should()
        .dependOnClassesThat()
        .haveSimpleNameEndingWith("Repository")
        .orShould()
        .dependOnClassesThat(simpleNameEndingWith("Entity").and(resideInAPackage("com.triageai..")))
        .allowEmptyShould(true)
        .check(production);
  }

  @Test
  void repositoriesAreOnlyUsedInsideTheirOwnPackage() {
    classes()
        .that()
        .haveSimpleNameEndingWith("Repository")
        .should()
        .bePackagePrivate()
        .allowEmptyShould(true)
        .check(production);
  }

  @Test
  void entitiesAreOnlyUsedInsideTheirOwnPackage() {
    classes()
        .that()
        .haveSimpleNameEndingWith("Entity")
        .should()
        .bePackagePrivate()
        .allowEmptyShould(true)
        .check(production);
  }

  @Test
  void dependenciesAreInjectedThroughTheConstructor() {
    noFields()
        .should()
        .beAnnotatedWith("org.springframework.beans.factory.annotation.Autowired")
        .orShould()
        .beAnnotatedWith("org.springframework.beans.factory.annotation.Value")
        .allowEmptyShould(true)
        .check(production);
  }

  @Test
  void timeComesFromTheInjectedClock() {
    noClasses().should().callMethod(Instant.class, "now").check(production);
  }
}

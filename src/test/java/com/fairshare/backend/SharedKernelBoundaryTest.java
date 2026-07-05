package com.fairshare.backend;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

public class SharedKernelBoundaryTest {

  @Test
  void sharedKernelDependsOnNoFeatureModule() {
    JavaClasses classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.fairshare.backend");

    ArchRule rule =
        noClasses()
            .that()
            .resideInAPackage("..backend.shared..")
            .should()
            .dependOnClassesThat(
                resideInAPackage("com.fairshare.backend..")
                    .and(not(resideInAPackage("..backend.shared.."))))
            .as("the shared kernel must not depend on any feature module");

    rule.check(classes);
  }
}

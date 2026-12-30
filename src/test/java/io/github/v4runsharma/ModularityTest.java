package io.github.v4runsharma;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import io.github.v4runsharma.accounts.AccountPostings;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

  @Test
  void modulesRespectTheirBoundaries() {
    ApplicationModules.of(MoneyFollowsApplication.class).verify();
  }

  @Test
  void onlyPostingServiceChangesBalances() {
    noClasses()
        .that().resideOutsideOfPackage("..accounts..")
        .and().doNotHaveSimpleName("PostingService")
        .should().dependOnClassesThat().areAssignableTo(AccountPostings.class)
        .check(new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackagesOf(MoneyFollowsApplication.class));
  }

}

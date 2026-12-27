package io.github.v4runsharma;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

  @Test
  void modulesRespectTheirBoundaries() {
    ApplicationModules.of(MoneyFollowsApplication.class).verify();
  }

}

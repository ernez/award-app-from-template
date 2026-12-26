package pl.piomin.services.myaward;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** D-16 spike: module verification passes on Spring Boot 4.2 with the generated packages on the classpath. */
class ModulithStructureTest {

    @Test
    void moduleStructureIsValid() {
        ApplicationModules.of(Application.class).verify();
    }
}

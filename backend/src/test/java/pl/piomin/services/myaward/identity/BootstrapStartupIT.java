package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.Keycloak;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pl.piomin.services.myaward.shared.Role;
import pl.piomin.services.myaward.support.KeycloakContainerConfig;

/**
 * The bootstrap runs at application start against a real Keycloak: three users with exact roles, safe to repeat,
 * and no credential in the log output.
 */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest
@Import(KeycloakContainerConfig.class)
class BootstrapStartupIT {

    // Generated at runtime: no credential literal lives in the repository.
    private static final String ADMIN_EMAIL = "boot-admin-" + UUID.randomUUID() + "@example.test";
    private static final String COMPANY_EMAIL = "boot-company-" + UUID.randomUUID() + "@example.test";
    private static final String SHOPPER_EMAIL = "boot-shopper-" + UUID.randomUUID() + "@example.test";
    private static final String ADMIN_PASSWORD = newPassword();
    private static final String COMPANY_PASSWORD = newPassword();
    private static final String SHOPPER_PASSWORD = newPassword();

    @DynamicPropertySource
    static void bootstrapProperties(DynamicPropertyRegistry registry) {
        registry.add("myaward.bootstrap.enabled", () -> "true");
        registry.add("myaward.bootstrap.admin.email", () -> ADMIN_EMAIL);
        registry.add("myaward.bootstrap.admin.password", () -> ADMIN_PASSWORD);
        registry.add("myaward.bootstrap.company.email", () -> COMPANY_EMAIL);
        registry.add("myaward.bootstrap.company.password", () -> COMPANY_PASSWORD);
        registry.add("myaward.bootstrap.shopper.email", () -> SHOPPER_EMAIL);
        registry.add("myaward.bootstrap.shopper.password", () -> SHOPPER_PASSWORD);
    }

    @Autowired
    IdentityAdmin identityAdmin;

    @Autowired
    BootstrapRunner runner;

    @Test
    void startupCreatedThreeUsersWithExactRolesAndRepeatingLeavesOneEach(CapturedOutput output) {
        assertThat(identityAdmin.findRoles(ADMIN_EMAIL)).contains(Set.of(Role.ADMIN));
        assertThat(identityAdmin.findRoles(COMPANY_EMAIL)).contains(Set.of(Role.COMPANY));
        assertThat(identityAdmin.findRoles(SHOPPER_EMAIL)).contains(Set.of(Role.SHOPPER));

        runner.run(new DefaultApplicationArguments());

        try (Keycloak master = KeycloakContainerConfig.masterAdmin()) {
            for (String email : new String[] {ADMIN_EMAIL, COMPANY_EMAIL, SHOPPER_EMAIL}) {
                assertThat(master.realm(KeycloakContainerConfig.REALM).users().searchByEmail(email, true))
                        .as("Keycloak users for %s", email.substring(0, email.indexOf('@')))
                        .hasSize(1);
            }
        }
        assertThat(identityAdmin.findRoles(ADMIN_EMAIL)).contains(Set.of(Role.ADMIN));

        assertThat(output.getAll())
                .contains("Bootstrap")
                .doesNotContain(ADMIN_PASSWORD)
                .doesNotContain(COMPANY_PASSWORD)
                .doesNotContain(SHOPPER_PASSWORD)
                .doesNotContain(KeycloakContainerConfig.backendClientSecret());
    }

    private static String newPassword() {
        return "Pw" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    }
}

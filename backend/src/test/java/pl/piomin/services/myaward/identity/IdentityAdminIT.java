package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import pl.piomin.services.myaward.identity.IdentityAdmin.EnsureResult;
import pl.piomin.services.myaward.shared.Role;
import pl.piomin.services.myaward.support.KeycloakContainerConfig;
import pl.piomin.services.myaward.support.KeycloakTokenClient;

/** The IdentityAdmin port against a real Keycloak 26.8.2, and the real token reaching the resource server. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(KeycloakContainerConfig.class)
class IdentityAdminIT {

    static final String SHOPPER_REDIRECT = "pl.piomin.services.myaward.shopper://oauth/callback";

    @Autowired
    IdentityAdmin identityAdmin;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    final KeycloakTokenClient tokens = new KeycloakTokenClient(KeycloakContainerConfig.issuer());

    @Test
    void shopperCreatedThroughThePortSignsInAndReachesTheApi() throws Exception {
        String email = uniqueEmail("shopper");
        String password = newPassword();

        EnsureResult result = identityAdmin.ensureUser(email, "Sam Shopper", password, Set.of(Role.SHOPPER));

        assertThat(result).isEqualTo(EnsureResult.CREATED);
        assertThat(identityAdmin.findRoles(email)).contains(Set.of(Role.SHOPPER));

        String token = tokens.signIn("myaward-shopper", SHOPPER_REDIRECT, email, password);
        Map<String, Object> payload = KeycloakTokenClient.payload(token);
        assertThat(KeycloakTokenClient.audience(payload)).contains("myaward-api");
        assertThat(KeycloakTokenClient.roles(payload)).containsExactly("shopper");

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Sam Shopper"))
                .andExpect(jsonPath("$.roles.length()").value(1))
                .andExpect(jsonPath("$.roles[0]").value("shopper"));

        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM app_user WHERE subject = ?", Integer.class, payload.get("sub"));
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void secondCallWithAnotherPasswordIsUnchangedAndKeepsTheFirstPassword() {
        String email = uniqueEmail("repeat");
        String first = newPassword();
        String second = newPassword();

        assertThat(identityAdmin.ensureUser(email, "Rita Repeat", first, Set.of(Role.SHOPPER)))
                .isEqualTo(EnsureResult.CREATED);
        assertThat(identityAdmin.ensureUser(email.toUpperCase(), "Rita Repeat", second, Set.of(Role.SHOPPER)))
                .isEqualTo(EnsureResult.UNCHANGED);

        assertThat(tokens.signIn("myaward-shopper", SHOPPER_REDIRECT, email, first)).isNotBlank();
        assertThatThrownBy(() -> tokens.signIn("myaward-shopper", SHOPPER_REDIRECT, email, second))
                .isInstanceOf(KeycloakTokenClient.LoginRefusedException.class);
    }

    @Test
    void changedRoleSetReconcilesToExactlyTheNewSet() {
        String email = uniqueEmail("reconcile");

        identityAdmin.ensureUser(email, "Rex Reconcile", newPassword(), Set.of(Role.SHOPPER));

        assertThat(identityAdmin.ensureUser(email, "Rex Reconcile", newPassword(), Set.of(Role.COMPANY)))
                .isEqualTo(EnsureResult.ROLES_RECONCILED);
        assertThat(identityAdmin.findRoles(email)).contains(Set.of(Role.COMPANY));

        assertThat(identityAdmin.ensureUser(email, "Rex Reconcile", newPassword(), Set.of(Role.ADMIN, Role.COMPANY)))
                .isEqualTo(EnsureResult.ROLES_RECONCILED);
        assertThat(identityAdmin.findRoles(email)).contains(Set.of(Role.ADMIN, Role.COMPANY));
    }

    @Test
    void staffNeverHoldCustomerAndACustomerHoldsExactlyCustomer() {
        for (Role staff : new Role[] {Role.ADMIN, Role.COMPANY, Role.SHOPPER}) {
            String email = uniqueEmail("staff-" + staff.claim());
            identityAdmin.ensureUser(email, "Stan Staff", newPassword(), Set.of(staff));

            assertThat(identityAdmin.findRoles(email).orElseThrow())
                    .as("effective roles of a %s user", staff.claim())
                    .containsExactly(staff)
                    .doesNotContain(Role.CUSTOMER);
        }

        String customer = uniqueEmail("customer");
        identityAdmin.ensureUser(customer, "Cora Customer", newPassword(), Set.of(Role.CUSTOMER));

        assertThat(identityAdmin.findRoles(customer)).contains(Set.of(Role.CUSTOMER));
    }

    @Test
    void unknownEmailHasNoRoles() {
        assertThat(identityAdmin.findRoles(uniqueEmail("nobody"))).isEmpty();
    }

    @Test
    void blankClientSecretFailsBeforeAnyNetworkCallWithoutEchoingValues() {
        KeycloakIdentityAdmin adapter = new KeycloakIdentityAdmin(new KeycloakAdminProperties(
                "http://unreachable.invalid:1", "myaward", "myaward-backend", " "));

        assertThatThrownBy(() -> adapter.ensureUser(uniqueEmail("blank"), "Blank Secret", newPassword(), Set.of(Role.SHOPPER)))
                .isInstanceOf(IdentityAdminException.class)
                .hasMessageContaining("secret");
    }

    @Test
    void wrongClientSecretFailsWithTheStatusButNotTheSecret() {
        String wrongSecret = "wrong-" + UUID.randomUUID();
        KeycloakIdentityAdmin adapter = new KeycloakIdentityAdmin(new KeycloakAdminProperties(
                KeycloakContainerConfig.baseUrl(), KeycloakContainerConfig.REALM, "myaward-backend", wrongSecret));
        try {
            assertThatThrownBy(() -> adapter.ensureUser(uniqueEmail("wrong"), "Wrong Secret", newPassword(), Set.of(Role.SHOPPER)))
                    .isInstanceOf(IdentityAdminException.class)
                    .hasMessageNotContaining(wrongSecret)
                    .hasMessageNotContaining(KeycloakContainerConfig.backendClientSecret())
                    .hasNoCause()
                    .satisfies(e -> assertThat(((IdentityAdminException) e).status()).as(e.getMessage()).isEqualTo(401));
            assertThat(adapter.toString()).doesNotContain(wrongSecret);
        } finally {
            adapter.close();
        }
    }

    @Test
    void propertiesToStringOmitsTheSecret() {
        String secret = "s-" + UUID.randomUUID();

        assertThat(new KeycloakAdminProperties("http://kc", "myaward", "myaward-backend", secret).toString())
                .doesNotContain(secret)
                .contains("clientSecret=***");
    }

    @Test
    void emptyRoleSetAndEmailWithoutAtSignAreIllegalArguments() {
        assertThatThrownBy(() -> identityAdmin.ensureUser(uniqueEmail("noroles"), "No Roles", newPassword(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> identityAdmin.ensureUser("not-an-email", "No At", newPassword(), Set.of(Role.SHOPPER)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> identityAdmin.ensureUser(uniqueEmail("nopw"), "No Pw", " ", Set.of(Role.SHOPPER)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> identityAdmin.findRoles("not-an-email"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.test";
    }

    /** Sixteen characters, generated at runtime: no password literal lives in the repository. */
    static String newPassword() {
        return "Pw" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    }
}

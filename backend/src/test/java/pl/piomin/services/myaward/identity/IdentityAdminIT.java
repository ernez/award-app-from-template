package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.boot.DefaultApplicationArguments;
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
    static final String CUSTOMER_REDIRECT = "pl.piomin.services.myaward.customer://oauth/callback";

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
    void preRegisteredAccountWithTheStaffEmailIsRefusedAndKeepsItsPasswordAndRoles() {
        // Someone registered the staff email on the open login page before the backend first ran with it.
        String email = uniqueEmail("preregistered");
        String attackerPassword = newPassword();
        String bootstrapPassword = newPassword();
        createSelfRegisteredCustomer(email, attackerPassword);

        assertThatThrownBy(() -> identityAdmin.ensureUser(email, "Bootstrap Admin", bootstrapPassword, Set.of(Role.ADMIN)))
                .isInstanceOf(UnmanagedAccountException.class)
                .hasMessageNotContaining(email)
                .hasMessageNotContaining(bootstrapPassword)
                .hasNoCause();

        assertThat(identityAdmin.findRoles(email)).contains(Set.of(Role.CUSTOMER));
        assertThat(tokens.signIn("myaward-customer", CUSTOMER_REDIRECT, email, attackerPassword)).isNotBlank();
        assertThatThrownBy(() -> tokens.signIn("myaward-customer", CUSTOMER_REDIRECT, email, bootstrapPassword))
                .isInstanceOf(KeycloakTokenClient.LoginRefusedException.class);
    }

    @Test
    void realCustomerSharingABootstrapEmailKeepsTheCustomerRoleForEveryStaffRole() {
        for (Role staff : new Role[] {Role.ADMIN, Role.COMPANY, Role.SHOPPER}) {
            String email = uniqueEmail("customer-" + staff.claim());
            createSelfRegisteredCustomer(email, newPassword());

            assertThatThrownBy(() -> identityAdmin.ensureUser(email, "Someone", newPassword(), Set.of(staff)))
                    .as("staff role %s", staff.claim())
                    .isInstanceOf(UnmanagedAccountException.class);

            assertThat(identityAdmin.findRoles(email)).as("roles after the refusal").contains(Set.of(Role.CUSTOMER));
        }
    }

    @Test
    void bootstrapRunnerStopsStartupOnAPreRegisteredAccountAndGrantsNothing() {
        String email = uniqueEmail("runner-preregistered");
        createSelfRegisteredCustomer(email, newPassword());
        String password = newPassword();
        BootstrapProperties properties = new BootstrapProperties(true,
                new BootstrapProperties.Account(email, password, null),
                new BootstrapProperties.Account(null, null, null),
                new BootstrapProperties.Account(null, null, null));

        assertThatThrownBy(() -> new BootstrapRunner(identityAdmin, properties).run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("admin")
                .hasMessageContaining("was not created by the backend")
                .hasMessageNotContaining(email)
                .hasMessageNotContaining(password);

        assertThat(identityAdmin.findRoles(email)).contains(Set.of(Role.CUSTOMER));
    }

    @Test
    void accountCreatedByThePortIsMarkedAndAReRunReconcilesItWhileAnUnmarkedTwinIsNot() {
        String email = uniqueEmail("marked");
        identityAdmin.ensureUser(email, "Mark Marked", newPassword(), Set.of(Role.SHOPPER));

        try (Keycloak master = KeycloakContainerConfig.masterAdmin()) {
            String id = master.realm(KeycloakContainerConfig.REALM).users().searchByEmail(email, true).get(0).getId();
            assertThat(master.realm(KeycloakContainerConfig.REALM).users().get(id).groups())
                    .extracting(group -> group.getName())
                    .containsExactly(KeycloakIdentityAdmin.PROVISIONED_GROUP);
            // Removing the mark makes the very same account foreign to the port: it is refused from now on.
            for (var group : master.realm(KeycloakContainerConfig.REALM).users().get(id).groups()) {
                master.realm(KeycloakContainerConfig.REALM).users().get(id).leaveGroup(group.getId());
            }
        }

        assertThatThrownBy(() -> identityAdmin.ensureUser(email, "Mark Marked", newPassword(), Set.of(Role.ADMIN)))
                .isInstanceOf(UnmanagedAccountException.class);
        assertThat(identityAdmin.findRoles(email)).contains(Set.of(Role.SHOPPER));
    }

    @Test
    void realmRejectsAPasswordShorterThanTheBootstrapRuleAndAcceptsOneThatMeetsIt() {
        String email = uniqueEmail("policy");
        try (Keycloak master = KeycloakContainerConfig.masterAdmin()) {
            assertThat(createUserStatus(master, email, "Short1pw")).as("8 characters").isEqualTo(400);
            assertThat(createUserStatus(master, email, "Elevenchar1")).as("11 characters").isEqualTo(400);
            assertThat(createUserStatus(master, email, email)).as("the email itself").isEqualTo(400);
            assertThat(createUserStatus(master, email, newPassword())).as("16 characters").isEqualTo(201);
        }
    }

    @Test
    void aRefreshTokenWorksOnceAndItsReplayIsRefused() {
        String email = uniqueEmail("rotation");
        String password = newPassword();
        identityAdmin.ensureUser(email, "Rot Ation", password, Set.of(Role.SHOPPER));

        Map<String, Object> first = tokens.signInForTokens("myaward-shopper", SHOPPER_REDIRECT, email, password);
        String original = (String) first.get("refresh_token");
        assertThat(original).isNotBlank();

        KeycloakTokenClient.RefreshResult rotated = tokens.refresh("myaward-shopper", original);
        assertThat(rotated.status()).isEqualTo(200);
        assertThat((String) rotated.body().get("refresh_token")).isNotBlank().isNotEqualTo(original);

        KeycloakTokenClient.RefreshResult replay = tokens.refresh("myaward-shopper", original);
        assertThat(replay.status()).as("replay of the used refresh token").isEqualTo(400);
        assertThat(replay.body()).doesNotContainKey("access_token");
    }

    private static int createUserStatus(Keycloak master, String email, String password) {
        CredentialRepresentation credential = new CredentialRepresentation();
        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setValue(password);
        credential.setTemporary(false);
        UserRepresentation user = new UserRepresentation();
        user.setUsername(email);
        user.setEmail(email);
        user.setFirstName("Pol");
        user.setLastName("Icy");
        user.setEnabled(true);
        user.setCredentials(List.of(credential));
        try (Response response = master.realm(KeycloakContainerConfig.REALM).users().create(user)) {
            return response.getStatus();
        }
    }

    /** What the open registration page produces: an enabled user with a password and the realm default role. */
    private static void createSelfRegisteredCustomer(String email, String password) {
        try (Keycloak master = KeycloakContainerConfig.masterAdmin()) {
            CredentialRepresentation credential = new CredentialRepresentation();
            credential.setType(CredentialRepresentation.PASSWORD);
            credential.setValue(password);
            credential.setTemporary(false);
            UserRepresentation user = new UserRepresentation();
            user.setUsername(email);
            user.setEmail(email);
            user.setFirstName("Pre");
            user.setLastName("Registered");
            user.setEnabled(true);
            user.setEmailVerified(false);
            user.setCredentials(List.of(credential));
            try (Response response = master.realm(KeycloakContainerConfig.REALM).users().create(user)) {
                assertThat(response.getStatus()).isEqualTo(201);
            }
        }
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

package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pl.piomin.services.myaward.shared.Role;
import pl.piomin.services.myaward.support.KeycloakContainerConfig;
import pl.piomin.services.myaward.support.KeycloakTokenClient;
import pl.piomin.services.myaward.support.KeycloakTokenClient.LoginRefusedException;
import pl.piomin.services.myaward.support.RoleProbeConfig;

/**
 * Per-client token matrix against a real Keycloak 26.8.2 and the real resource server: every public client against
 * every role. Keycloak lets any user sign in on any client (research Pitfall 3); what differs is the token, which
 * carries a role only where the client's scope mapping allows it. Then the resource server answers 403 on every
 * role-gated route: "signed in, then refused".
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({KeycloakContainerConfig.class, RoleProbeConfig.class})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RealKeycloakTokenIT {

    private static final String UI = "myaward-ui";
    private static final String SHOPPER_APP = "myaward-shopper";
    private static final String CUSTOMER_APP = "myaward-customer";

    private static final String UI_REDIRECT = "http://localhost:5173/";
    private static final String SHOPPER_REDIRECT = "pl.piomin.services.myaward.shopper://oauth/callback";
    private static final String CUSTOMER_REDIRECT = "pl.piomin.services.myaward.customer://oauth/callback";

    private static final List<String> PROBES = List.of(
            "/api/admin/probe", "/api/company/probe", "/api/shopper/probe", "/api/customer/probe");

    @Autowired
    IdentityAdmin identityAdmin;

    @Autowired
    MockMvc mockMvc;

    private final KeycloakTokenClient tokens = new KeycloakTokenClient(KeycloakContainerConfig.issuer());
    private final Map<Role, String> emails = new EnumMap<>(Role.class);
    private final Map<Role, String> passwords = new EnumMap<>(Role.class);

    @BeforeAll
    void createOneUserPerRole() {
        for (Role role : Role.values()) {
            String email = role.claim() + "-matrix-" + UUID.randomUUID() + "@example.test";
            String password = "Pw" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
            identityAdmin.ensureUser(email, "Matrix " + role.claim(), password, Set.of(role));
            emails.put(role, email);
            passwords.put(role, password);
        }
    }

    /** Every client against every role: 12 rows. The one matching pair per client yields the role, the rest none. */
    static Stream<Arguments> matrix() {
        List<Arguments> rows = new ArrayList<>();
        for (Role user : Role.values()) {
            rows.add(row(UI, UI_REDIRECT, user, user == Role.ADMIN || user == Role.COMPANY));
            rows.add(row(SHOPPER_APP, SHOPPER_REDIRECT, user, user == Role.SHOPPER));
            rows.add(row(CUSTOMER_APP, CUSTOMER_REDIRECT, user, user == Role.CUSTOMER));
        }
        return rows.stream();
    }

    private static Arguments row(String client, String redirect, Role user, boolean mapped) {
        return Arguments.of(client, redirect, user, mapped ? List.of(user.claim()) : List.<String>of());
    }

    @ParameterizedTest(name = "{2} on {0} gets roles {3}")
    @MethodSource("matrix")
    void tokenCarriesOnlyTheRoleTheClientMapsAndTheApiAgrees(
            String client, String redirect, Role user, List<String> expectedRoles) throws Exception {
        String token = tokens.signIn(client, redirect, emails.get(user), passwords.get(user));

        Map<String, Object> payload = KeycloakTokenClient.payload(token);
        assertThat(KeycloakTokenClient.roles(payload)).containsExactlyElementsOf(expectedRoles);
        assertThat(KeycloakTokenClient.audience(payload)).contains("myaward-api");

        ResultActions me = mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(expectedRoles.size()));
        for (int i = 0; i < expectedRoles.size(); i++) {
            me.andExpect(jsonPath("$.roles[" + i + "]").value(expectedRoles.get(i)));
        }

        for (String probe : PROBES) {
            String routeRole = probe.split("/")[2];
            int expected = expectedRoles.contains(routeRole) ? 200 : 403;
            mockMvc.perform(get(probe).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().is(expected));
        }
    }

    @Test
    void staffOnTheCustomerClientGetNoRoleSoStaffNeverHoldCustomer() {
        for (Role staff : new Role[] {Role.ADMIN, Role.COMPANY, Role.SHOPPER}) {
            String token = tokens.signIn(CUSTOMER_APP, CUSTOMER_REDIRECT, emails.get(staff), passwords.get(staff));

            assertThat(KeycloakTokenClient.roles(KeycloakTokenClient.payload(token)))
                    .as("roles of a %s user on the customer client", staff.claim())
                    .isEmpty();
        }
    }

    @Test
    void wrongPasswordIsRefusedAndNoTokenIsIssued() {
        String email = emails.get(Role.SHOPPER);
        String wrong = "Wrong" + UUID.randomUUID().toString().replace("-", "");

        assertThatThrownBy(() -> tokens.signIn(SHOPPER_APP, SHOPPER_REDIRECT, email, wrong))
                .isInstanceOf(LoginRefusedException.class);
    }

    @Test
    void unknownUserIsRefused() {
        assertThatThrownBy(() -> tokens.signIn(SHOPPER_APP, SHOPPER_REDIRECT,
                "nobody-" + UUID.randomUUID() + "@example.test", "Pw" + UUID.randomUUID()))
                .isInstanceOf(LoginRefusedException.class);
    }

    @Test
    void anUnregisteredRedirectUriNeverYieldsAToken() {
        assertThatThrownBy(() -> tokens.signIn(SHOPPER_APP, "https://evil.invalid/callback",
                emails.get(Role.SHOPPER), passwords.get(Role.SHOPPER)))
                .isInstanceOf(LoginRefusedException.class);
    }
}

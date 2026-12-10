package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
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

    static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.test";
    }

    /** Sixteen characters, generated at runtime: no password literal lives in the repository. */
    static String newPassword() {
        return "Pw" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    }
}

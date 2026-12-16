package pl.piomin.services.myaward.shared;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import pl.piomin.services.myaward.support.PostgresContainerConfig;
import pl.piomin.services.myaward.support.TestJwtIssuer;

/** The server validates signature, issuer, audience and time regardless of what any client checks. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfig.class)
class JwtValidationIT {

    @Autowired
    MockMvc mockMvc;

    private void assertUnauthorized(String token) throws Exception {
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenIsAccepted() throws Exception {
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + TestJwtIssuer.token().name("Valid").roles("customer").build())).andExpect(status().isOk());
    }

    @Test
    void noAuthorizationHeaderIsRejected() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void garbageTokenIsRejected() throws Exception {
        assertUnauthorized("not.a.jwt");
    }

    @Test
    void wrongAudienceIsRejected() throws Exception {
        assertUnauthorized(TestJwtIssuer.token().audience("some-other-api").build());
    }

    @Test
    void missingAudienceIsRejected() throws Exception {
        assertUnauthorized(TestJwtIssuer.token().noAudience().build());
    }

    @Test
    void wrongIssuerIsRejected() throws Exception {
        assertUnauthorized(TestJwtIssuer.token().issuer("http://evil.example.test/realms/myaward").build());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        assertUnauthorized(TestJwtIssuer.token().expiresAt(Instant.now().minus(Duration.ofMinutes(15))).build());
    }

    @Test
    void notYetValidTokenIsRejected() throws Exception {
        assertUnauthorized(TestJwtIssuer.token().notBefore(Instant.now().plus(Duration.ofMinutes(10))).build());
    }

    @Test
    void tokenSignedByUnknownKeyIsRejected() throws Exception {
        assertUnauthorized(TestJwtIssuer.token().signedByForeignKey().build());
    }

    @Test
    void algNoneTokenIsRejected() throws Exception {
        assertUnauthorized(TestJwtIssuer.token().unsigned().build());
    }
}

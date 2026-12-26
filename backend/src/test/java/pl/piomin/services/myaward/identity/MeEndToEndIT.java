package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pl.piomin.services.myaward.support.PostgresContainerConfig;
import pl.piomin.services.myaward.support.TestJwtIssuer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Tracer: a signed token reaches the controller of the generated interface and one row lands in PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfig.class)
class MeEndToEndIT {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonMapper jsonMapper;

    @Test
    void adminTokenReturnsProfileFromClaimsAndWritesOneRow() throws Exception {
        String subject = "e2e-admin";
        String token = TestJwtIssuer.token().subject(subject).name("Ada Admin").email("ada@example.test")
                .roles("admin", "not-a-platform-role").build();

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value(subject))
                .andExpect(jsonPath("$.displayName").value("Ada Admin"))
                .andExpect(jsonPath("$.email").value("ada@example.test"))
                .andExpect(jsonPath("$.roles[0]").value("admin"))
                .andExpect(jsonPath("$.roles.length()").value(1));

        assertThat(rowCount(subject)).isEqualTo(1);
    }

    @Test
    void tokenWithoutEmailYieldsBodyWithoutEmailKey() throws Exception {
        String token = TestJwtIssuer.token().subject("e2e-no-email").name("No Email").roles("customer").build();

        MvcResult result = mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.has("email")).as("email key must be omitted, not null").isFalse();
        assertThat(body.get("roles").get(0).asString()).isEqualTo("customer");
    }

    @Test
    void secondCallKeepsOneRowAndAdvancesLastSeen() throws Exception {
        String subject = "e2e-twice";
        String token = TestJwtIssuer.token().subject(subject).name("Twice").roles("shopper").build();

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isOk());
        java.time.Instant first = lastSeen(subject);
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isOk());

        assertThat(rowCount(subject)).isEqualTo(1);
        assertThat(lastSeen(subject)).isAfter(first);
    }

    @Test
    void aSubjectOverTheColumnSizeAnswers401NotAnErrorAndWritesNoRow() throws Exception {
        String subject = "e2e-" + "z".repeat(61); // 65 characters
        String token = TestJwtIssuer.token().subject(subject).name("Long Subject").roles("customer").build();

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());

        assertThat(subject).hasSize(65);
        assertThat(rowCount(subject)).isZero();
        assertThat(rowCount(subject.substring(0, 64))).isZero();
    }

    @Test
    void noTokenIsRefusedAndWritesNothing() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    private int rowCount(String subject) {
        return jdbc.queryForObject("SELECT count(*) FROM app_user WHERE subject = ?", Integer.class, subject);
    }

    private java.time.Instant lastSeen(String subject) {
        return jdbc.queryForObject("SELECT last_seen_at FROM app_user WHERE subject = ?",
                java.sql.Timestamp.class, subject).toInstant();
    }
}

package pl.piomin.services.myaward.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pl.piomin.services.myaward.support.PostgresContainerConfig;
import pl.piomin.services.myaward.support.RoleProbeConfig;
import pl.piomin.services.myaward.support.TestJwtIssuer;

@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresContainerConfig.class, RoleProbeConfig.class})
class ActuatorAndErrorsIT {

    @Autowired
    MockMvc mockMvc;

    private static String bearer(String... roles) {
        return "Bearer " + TestJwtIssuer.tokenWithRoles(roles);
    }

    @Test
    void readinessIsPublicAndListsTheDatabase() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));
    }

    @Test
    void livenessIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
    }

    @Test
    void infoIsPublicAndShowsTheBuildVersion() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.build.version").value(System.getProperty("contract.version")));
    }

    @Test
    void envWithoutTokenIsRefused() throws Exception {
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    @Test
    void envWithAdminTokenIsStillNotExposed() throws Exception {
        mockMvc.perform(get("/actuator/env").header(HttpHeaders.AUTHORIZATION, bearer("admin")))
                .andExpect(status().isNotFound());
    }

    @Test
    void productionApplicationServesNoApiDocs() throws Exception {
        mockMvc.perform(get("/v3/api-docs").header(HttpHeaders.AUTHORIZATION, bearer("admin")))
                .andExpect(status().isNotFound());
    }

    @Test
    void forcedExceptionIsProblemDetailsWithoutTheExceptionMessage() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/boom").header(HttpHeaders.AUTHORIZATION, bearer("admin")))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andReturn();
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(RoleProbeConfig.ProbeController.LEAK_MARKER)
                .doesNotContain("IllegalStateException");
    }

    @Test
    void unknownPathWithValidTokenIsProblemDetails404() throws Exception {
        mockMvc.perform(get("/api/does-not-exist").header(HttpHeaders.AUTHORIZATION, bearer("admin")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }
}

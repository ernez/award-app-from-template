package pl.piomin.services.myaward.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Generic framework errors with a valid token are Problem Details with the project shape and no internals. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresContainerConfig.class, RoleProbeConfig.class})
class ProblemDetailsFrameworkErrorsIT {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JsonMapper jsonMapper;

    private static String admin() {
        return "Bearer " + TestJwtIssuer.tokenWithRoles("admin");
    }

    private JsonNode assertProblem(MvcResult result, int expectedStatus) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
        assertThat(result.getResponse().getContentType()).startsWith("application/problem+json");
        String body = result.getResponse().getContentAsString();
        JsonNode json = jsonMapper.readTree(body);
        assertThat(json.path("status").asInt()).isEqualTo(expectedStatus);
        assertThat(json.path("title").asString()).isNotBlank();
        // The contract requires title and status; type is optional and Spring omits the default about:blank.
        assertThat(json.path("type").isMissingNode() || json.path("type").isString()).isTrue();
        assertThat(body).doesNotContain("<html").doesNotContain("<!DOCTYPE")
                .doesNotContain("Exception").doesNotContain("org.springframework").doesNotContain("java.")
                .doesNotContain("\tat ").doesNotContain("stackTrace").doesNotContain("trace");
        return json;
    }

    @Test
    void unknownRouteIs404Problem() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/no-such-route").header(HttpHeaders.AUTHORIZATION, admin()))
                .andReturn();
        assertProblem(result, 404);
    }

    @Test
    void wrongMethodOnMeIs405ProblemWithAllowHeader() throws Exception {
        MvcResult result = mockMvc.perform(delete("/api/me").header(HttpHeaders.AUTHORIZATION, admin()))
                .andExpect(header().exists(HttpHeaders.ALLOW))
                .andReturn();
        assertProblem(result, 405);
        assertThat(result.getResponse().getHeader(HttpHeaders.ALLOW)).contains("GET");
    }

    @Test
    void unacceptableMediaTypeIs406Problem() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, admin())
                .accept(MediaType.APPLICATION_XML)).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(406);
        // A 406 cannot always be written as the requested type; the body, when present, must still be a problem.
        assertProblem(result, 406);
    }

    @Test
    void unsupportedContentTypeOnProbePostIs415Problem() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/probe-items").header(HttpHeaders.AUTHORIZATION, admin())
                .contentType(MediaType.TEXT_PLAIN).content("name=x")).andReturn();
        assertProblem(result, 415);
    }

    @Test
    void malformedJsonOnProbePostIs400ProblemWithoutParserDetails() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/probe-items").header(HttpHeaders.AUTHORIZATION, admin())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": ")).andReturn();
        JsonNode json = assertProblem(result, 400);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("Unexpected end").doesNotContain("JSON parse");
        assertThat(json.path("detail").asString()).doesNotContain("Jackson").doesNotContain("tools.jackson");
    }

    @Test
    void validJsonOnProbePostStillSucceedsAsPositiveControl() throws Exception {
        mockMvc.perform(post("/api/admin/probe-items").header(HttpHeaders.AUTHORIZATION, admin())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"ok\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void unauthenticatedUnknownRouteIs401NotFound404() throws Exception {
        mockMvc.perform(get("/api/no-such-route")).andExpect(status().isUnauthorized());
    }
}

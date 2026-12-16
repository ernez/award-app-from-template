package pl.piomin.services.myaward.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pl.piomin.services.myaward.support.PostgresContainerConfig;
import pl.piomin.services.myaward.support.RoleProbeConfig;
import pl.piomin.services.myaward.support.RoleProbeConfig.ProbeState;
import pl.piomin.services.myaward.support.TestJwtIssuer;
import pl.piomin.services.testprobe.api.model.PagedModel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Spike gaps for a full-size spec: bean validation on generated interfaces becomes Problem Details 400 with the
 * fixed field error vocabulary (never 500), and page, size and sort reach the controller.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresContainerConfig.class, RoleProbeConfig.class})
class GeneratedContractIT {

    private static final Set<String> VOCABULARY =
            Set.of("required", "email", "past", "unique", "invalid", "date-range", "not-found", "in-use");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JsonMapper jsonMapper;

    @Autowired
    ProbeState probeState;

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + TestJwtIssuer.tokenWithRoles("admin"));
    }

    private JsonNode postItem(String json, int expectedStatus) throws Exception {
        MvcResult result = mockMvc.perform(authorized(post("/api/admin/probe-items"))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(expectedStatus)).andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getList(String query, int expectedStatus) throws Exception {
        MvcResult result = mockMvc.perform(authorized(get("/api/admin/probe-items" + query)))
                .andExpect(status().is(expectedStatus)).andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString());
    }

    private static List<String> codesOf(JsonNode problem, String field) {
        List<String> codes = new ArrayList<>();
        for (JsonNode error : problem.get("errors")) {
            if (field.equals(error.path("field").asString(null))) {
                codes.add(error.get("code").asString());
            }
        }
        return codes;
    }

    private static void assertWellFormedErrors(JsonNode problem) {
        assertThat(problem.get("status").asInt()).isEqualTo(400);
        assertThat(problem.get("errors")).isNotEmpty();
        for (JsonNode error : problem.get("errors")) {
            assertThat(error.has("field")).isTrue();
            assertThat(error.has("message")).isTrue();
            assertThat(VOCABULARY).contains(error.get("code").asString());
        }
    }

    @Test
    void validBodyIsCreated() throws Exception {
        JsonNode created = postItem("{\"name\":\"Widget\",\"email\":\"a@b.test\",\"code\":\"AB12\",\"count\":3}", 201);
        assertThat(created.get("label").asString()).isEqualTo("Widget");
    }

    @Test
    void missingNameIsRequired() throws Exception {
        JsonNode problem = postItem("{}", 400);
        assertThat(codesOf(problem, "name")).containsExactly("required");
        assertWellFormedErrors(problem);
    }

    @Test
    void emptyNameReportsOnlyRequired() throws Exception {
        JsonNode problem = postItem("{\"name\":\"\"}", 400);
        assertThat(codesOf(problem, "name")).containsExactly("required");
        assertWellFormedErrors(problem);
    }

    @Test
    void tooLongNameIsInvalid() throws Exception {
        JsonNode problem = postItem("{\"name\":\"" + "x".repeat(21) + "\"}", 400);
        assertThat(codesOf(problem, "name")).containsExactly("invalid");
        assertWellFormedErrors(problem);
    }

    @Test
    void malformedEmailHasTheEmailCode() throws Exception {
        JsonNode problem = postItem("{\"name\":\"Widget\",\"email\":\"not-an-email\"}", 400);
        assertThat(codesOf(problem, "email")).containsExactly("email");
        assertWellFormedErrors(problem);
    }

    @Test
    void patternAndRangeViolationsAreInvalid() throws Exception {
        JsonNode problem = postItem("{\"name\":\"Widget\",\"code\":\"abc\",\"count\":11}", 400);
        assertThat(codesOf(problem, "code")).containsExactly("invalid");
        assertThat(codesOf(problem, "count")).containsExactly("invalid");
        assertWellFormedErrors(problem);
    }

    @Test
    void unreadableBodyIsProblemDetails400() throws Exception {
        mockMvc.perform(authorized(post("/api/admin/probe-items")).contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void sizeBelowMinimumIsInvalidNotServerError() throws Exception {
        JsonNode problem = getList("?size=0", 400);
        assertThat(codesOf(problem, "size")).containsExactly("invalid");
        assertWellFormedErrors(problem);
    }

    @Test
    void sizeAboveMaximumAndNegativePageAreInvalid() throws Exception {
        assertThat(codesOf(getList("?size=101", 400), "size")).containsExactly("invalid");
        assertThat(codesOf(getList("?page=-1", 400), "page")).containsExactly("invalid");
    }

    @Test
    void tooLongSearchTextIsInvalid() throws Exception {
        assertThat(codesOf(getList("?q=" + "x".repeat(51), 400), "q")).containsExactly("invalid");
    }

    @Test
    void nonNumericSizeIsInvalidOnThatParameter() throws Exception {
        JsonNode problem = getList("?size=abc", 400);
        assertThat(codesOf(problem, "size")).containsExactly("invalid");
        assertWellFormedErrors(problem);
    }

    @Test
    void pageSizeAndSortReachTheControllerAsAPageable() throws Exception {
        JsonNode body = getList("?page=1&size=2&sort=label,asc", 200);

        assertThat(probeState.lastPageable().getPageNumber()).isEqualTo(1);
        assertThat(probeState.lastPageable().getPageSize()).isEqualTo(2);
        assertThat(probeState.lastPageable().getSort()).isEqualTo(Sort.by(Sort.Order.asc("label")));
        // Pinned: a single comma-separated value arrives as two list elements.
        assertThat(probeState.lastRawSort()).containsExactly("label", "asc");

        // PagedModel with Reference entries round-trips with every required field present.
        PagedModel model = jsonMapper.readValue(body.toString(), PagedModel.class);
        assertThat(model.getContent()).hasSize(2);
        assertThat(model.getContent().get(0).getId()).isEqualTo(1L);
        assertThat(model.getContent().get(0).getLabel()).isEqualTo("one");
        assertThat(model.getPage().getNumber()).isEqualTo(1L);
        assertThat(model.getPage().getSize()).isEqualTo(2L);
        assertThat(model.getPage().getTotalElements()).isEqualTo(3L);
        assertThat(model.getPage().getTotalPages()).isEqualTo(2L);
        for (String field : List.of("number", "size", "totalElements", "totalPages")) {
            assertThat(body.get("page").has(field)).as(field).isTrue();
        }
        assertThat(body.get("content").get(0).has("id")).isTrue();
        assertThat(body.get("content").get(0).has("label")).isTrue();
    }

    @Test
    void repeatedSortParametersArriveAsWholeElements() throws Exception {
        getList("?sort=label,asc&sort=id,desc", 200);

        // Pinned: the repeated form keeps each "property,direction" pair as one element.
        assertThat(probeState.lastRawSort()).containsExactly("label,asc", "id,desc");
        assertThat(probeState.lastPageable().getSort())
                .isEqualTo(Sort.by(Sort.Order.asc("label"), Sort.Order.desc("id")));
    }

    @Test
    void sortWithoutDirectionAndDefaultsWork() throws Exception {
        getList("?sort=label", 200);
        assertThat(probeState.lastPageable().getSort()).isEqualTo(Sort.by("label"));
        getList("", 200);
        assertThat(probeState.lastPageable().getPageSize()).isEqualTo(20);
        assertThat(probeState.lastPageable().getSort().isUnsorted()).isTrue();
    }
}

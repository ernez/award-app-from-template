package pl.piomin.services.myaward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import pl.piomin.services.myaward.support.PostgresContainerConfig;
import pl.piomin.services.myaward.support.TestJwtIssuer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Optional drift check (ui-contract.md section 2): the runtime mappings, read from springdoc (test scope only),
 * must equal the hand-written spec on paths, methods, operationIds and success status codes. 401 and 403 are not
 * compared (springdoc cannot derive them; ContractSpecTest asserts them) and neither is info.version.
 * The test only reads the spec; nothing in this build writes it.
 */
@SpringBootTest(properties = {"springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=false"})
@AutoConfigureMockMvc
@Import(PostgresContainerConfig.class)
class ContractDriftTest {

    private static final List<String> HTTP_METHODS = List.of("get", "put", "post", "delete", "options", "head", "patch");

    private static JsonNode spec;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JsonMapper jsonMapper;

    @BeforeAll
    static void readSpec() throws IOException {
        String file = System.getProperty("contract.file");
        assertThat(file).as("system property contract.file (set by Surefire and Failsafe)").isNotBlank();
        spec = JsonMapper.builder().build().readTree(Files.readString(Path.of(file)));
    }

    private JsonNode runtimeDocument() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs").header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + TestJwtIssuer.tokenWithRoles("admin")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return jsonMapper.readTree(body);
    }

    @Test
    void runtimeMappingsEqualTheHandWrittenSpec() throws Exception {
        assertThat(differences(runtimeDocument(), spec)).isEmpty();
    }

    @Test
    void anEndpointMissingFromTheSpecIsReported() throws Exception {
        ObjectNode mutated = (ObjectNode) runtimeDocument().deepCopy();
        ObjectNode extra = jsonMapper.createObjectNode();
        extra.putObject("get").put("operationId", "listSecrets").putObject("responses").putObject("200");
        ((ObjectNode) mutated.get("paths")).set("/api/secrets", extra);

        assertThat(differences(mutated, spec)).anyMatch(d -> d.contains("/api/secrets"));
    }

    @Test
    void anOperationMissingAtRuntimeIsReported() throws Exception {
        ObjectNode mutated = (ObjectNode) runtimeDocument().deepCopy();
        ((ObjectNode) mutated.get("paths")).remove("/api/me");

        assertThat(differences(mutated, spec)).anyMatch(d -> d.contains("getMe"));
    }

    @Test
    void aRenamedOperationIdIsReported() throws Exception {
        ObjectNode mutated = (ObjectNode) runtimeDocument().deepCopy();
        ((ObjectNode) mutated.at("/paths/~1api~1me/get")).put("operationId", "whoAmI");

        assertThat(differences(mutated, spec)).anyMatch(d -> d.contains("whoAmI"));
    }

    /** Symmetric difference of the two operation surfaces, as readable lines; empty when they agree. */
    static List<String> differences(JsonNode runtime, JsonNode contract) {
        Set<String> actual = surface(runtime);
        Set<String> expected = surface(contract);
        List<String> differences = new ArrayList<>();
        actual.stream().filter(s -> !expected.contains(s)).forEach(s -> differences.add("only at runtime: " + s));
        expected.stream().filter(s -> !actual.contains(s)).forEach(s -> differences.add("only in spec: " + s));
        return differences;
    }

    /** One line per operation: method, path, operationId and the 2xx status codes. */
    private static Set<String> surface(JsonNode document) {
        Set<String> lines = new TreeSet<>();
        for (var path : document.get("paths").properties()) {
            for (String method : HTTP_METHODS) {
                JsonNode operation = path.getValue().get(method);
                if (operation == null) {
                    continue;
                }
                Set<String> success = new TreeSet<>();
                operation.path("responses").propertyNames().stream()
                        .filter(code -> code.startsWith("2")).forEach(success::add);
                lines.add(method.toUpperCase() + " " + path.getKey() + " operationId="
                        + operation.path("operationId").asString("") + " success=" + success);
            }
        }
        return lines;
    }
}

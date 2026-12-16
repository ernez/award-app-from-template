package pl.piomin.services.myaward;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Conformance of the hand-written contract. No Spring context and no Docker. The test only reads the file. */
class ContractSpecTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final List<String> HTTP_METHODS = List.of("get", "put", "post", "delete", "options", "head", "patch");

    private static String raw;
    private static JsonNode spec;

    @BeforeAll
    static void readSpec() throws IOException {
        String file = System.getProperty("contract.file");
        assertThat(file).as("system property contract.file (set by Surefire and Failsafe)").isNotBlank();
        raw = Files.readString(Path.of(file));
        spec = MAPPER.readTree(raw);
    }

    @Test
    void fileUsesLineFeedOnly() {
        assertThat(raw).doesNotContain("\r");
    }

    @Test
    void dialectIs31OrTheFallback303() {
        String openapi = spec.get("openapi").asString();
        assertThat(openapi.startsWith("3.1") || openapi.equals("3.0.3")).as("openapi=%s", openapi).isTrue();
    }

    @Test
    void infoVersionEqualsMavenVersion() {
        assertThat(System.getProperty("contract.version")).isNotBlank();
        assertThat(spec.at("/info/version").asString()).isEqualTo(System.getProperty("contract.version"));
    }

    @Test
    void serverIsTheRelativeRoot() {
        assertThat(spec.get("servers")).hasSize(1);
        assertThat(spec.at("/servers/0/url").asString()).isEqualTo("/");
    }

    @Test
    void getMeOperationIsDeclared() {
        assertThat(spec.at("/paths/~1api~1me/get/operationId").asString()).isEqualTo("getMe");
    }

    @Test
    void bearerSchemeIsAnHttpBearerScheme() {
        JsonNode bearer = spec.at("/components/securitySchemes/bearer");
        assertThat(bearer.get("type").asString()).isEqualTo("http");
        assertThat(bearer.get("scheme").asString()).isEqualTo("bearer");
    }

    @Test
    void onlyTheMePathExistsAndNoProbeLeaksIn() {
        List<String> paths = new ArrayList<>();
        spec.get("paths").propertyNames().forEach(paths::add);
        assertThat(paths).containsExactly("/api/me");
        assertThat(paths).noneMatch(path -> path.contains("probe") || path.contains("boom"));
    }

    @Test
    void everyOperationRequiresBearerAndDeclares401And403() {
        int operations = 0;
        for (var path : spec.get("paths").properties()) {
            for (String method : HTTP_METHODS) {
                JsonNode operation = path.getValue().get(method);
                if (operation == null) {
                    continue;
                }
                operations++;
                String where = method + " " + path.getKey();
                assertThat(operation.at("/security/0").has("bearer")).as(where + " requires bearer").isTrue();
                assertThat(operation.at("/responses").has("401")).as(where + " declares 401").isTrue();
                assertThat(operation.at("/responses").has("403")).as(where + " declares 403").isTrue();
            }
        }
        assertThat(operations).isPositive();
    }

    @Test
    void problemAndFieldErrorSchemasFollowTheErrorConvention() {
        assertThat(names(spec.at("/components/schemas/Problem/required"))).containsExactlyInAnyOrder("title", "status");
        assertThat(names(spec.at("/components/schemas/FieldError/required")))
                .containsExactlyInAnyOrder("code", "message");
        assertThat(names(spec.at("/components/schemas/FieldError/properties/code/enum")))
                .containsExactly("required", "email", "past", "unique", "invalid", "date-range", "not-found", "in-use");
    }

    @Test
    void noSchemaCarriesAnAmountOrPercentageProperty() {
        assertThat(forbiddenProperties(spec.at("/components/schemas"))).isEmpty();
    }

    @Test
    void theForbiddenPropertyCheckBitesOnAnAmountField() throws IOException {
        JsonNode tampered = MAPPER.readTree("""
                {"Reward": {"type": "object", "properties": {"amount": {"type": "number"},
                 "nested": {"type": "object", "properties": {"Percentage": {"type": "number"}}}}}}
                """);
        assertThat(forbiddenProperties(tampered)).containsExactlyInAnyOrder("amount", "Percentage");
    }

    /** Names of properties called amount or percentage anywhere below the node (the shopper never sets either). */
    private static List<String> forbiddenProperties(JsonNode node) {
        List<String> found = new ArrayList<>();
        collect(node, found);
        return found;
    }

    private static void collect(JsonNode node, List<String> found) {
        if (node.isObject()) {
            JsonNode properties = node.get("properties");
            if (properties != null && properties.isObject()) {
                properties.propertyNames().forEach(name -> {
                    if (Set.of("amount", "percentage").contains(name.toLowerCase())) {
                        found.add(name);
                    }
                });
            }
            node.forEach(child -> collect(child, found));
        } else if (node.isArray()) {
            node.forEach(child -> collect(child, found));
        }
    }

    private static List<String> names(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asString()));
        return values;
    }
}

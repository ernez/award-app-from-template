package pl.piomin.services.myaward;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Conformance of the hand-written contract. No Spring context and no Docker. The test only reads the file. */
class ContractSpecTest {

    private static String raw;
    private static JsonNode spec;

    @BeforeAll
    static void readSpec() throws IOException {
        String file = System.getProperty("contract.file");
        assertThat(file).as("system property contract.file (set by Surefire and Failsafe)").isNotBlank();
        raw = Files.readString(Path.of(file));
        spec = JsonMapper.builder().build().readTree(raw);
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
}

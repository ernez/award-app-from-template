package pl.piomin.services.myaward.support;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.admin.client.resource.ClientsResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Real-Keycloak infrastructure of the identity tests: one Keycloak 26.8.2 container per JVM, started lazily with the
 * production realm file imported, plus the PostgreSQL 18 container of every integration test. Tests that import this
 * do NOT import {@link PostgresContainerConfig}: the resource server then validates tokens issued by the real
 * Keycloak, never by {@link TestJwtIssuer}.
 *
 * <p>The realm file carries no secret for the backend client (plan 01-02, T-01-08), so after the import the secret of
 * {@code myaward-backend} is set through the admin API, exactly as {@code deploy/scripts/set-backend-secret.mjs}
 * does for the local stack. The secret and the master admin password are random per JVM and never printed.
 */
@TestConfiguration(proxyBeanMethods = false)
public class KeycloakContainerConfig {

    public static final String REALM = "myaward";
    public static final String AUDIENCE = "myaward-api";

    private static final String IMAGE = "quay.io/keycloak/keycloak:26.8.2";
    private static final String ADMIN_USER = "kc-test-admin";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ADMIN_PASSWORD = randomSecret();
    private static final String BACKEND_SECRET = randomSecret();

    private static GenericContainer<?> container;
    private static String baseUrl;

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18");
    }

    @Bean
    DynamicPropertyRegistrar keycloakProperties() {
        return KeycloakContainerConfig::registerProperties;
    }

    /** Points the admin adapter and the resource server at the real Keycloak. */
    public static void registerProperties(DynamicPropertyRegistry registry) {
        ensureStarted();
        registry.add("myaward.keycloak.admin-url", KeycloakContainerConfig::baseUrl);
        registry.add("myaward.keycloak.realm", () -> REALM);
        registry.add("myaward.keycloak.client-id", () -> "myaward-backend");
        registry.add("myaward.keycloak.client-secret", KeycloakContainerConfig::backendClientSecret);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", KeycloakContainerConfig::issuer);
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", KeycloakContainerConfig::jwkSetUri);
        registry.add("spring.security.oauth2.resourceserver.jwt.audiences", () -> AUDIENCE);
    }

    public static synchronized String baseUrl() {
        ensureStarted();
        return baseUrl;
    }

    public static String issuer() {
        return baseUrl() + "/realms/" + REALM;
    }

    public static String jwkSetUri() {
        return issuer() + "/protocol/openid-connect/certs";
    }

    public static String backendClientSecret() {
        ensureStarted();
        return BACKEND_SECRET;
    }

    /** A logged-in admin client of the master realm, for assertions that must not go through the backend adapter. */
    public static Keycloak masterAdmin() {
        return KeycloakBuilder.builder()
                .serverUrl(baseUrl())
                .realm("master")
                .clientId("admin-cli")
                .username(ADMIN_USER)
                .password(ADMIN_PASSWORD)
                .build();
    }

    private static synchronized void ensureStarted() {
        if (container != null) {
            return;
        }
        Path realmFile = Paths.get("..", "deploy", "keycloak", "myaward-realm.json").toAbsolutePath().normalize();
        if (!Files.isRegularFile(realmFile)) {
            throw new IllegalStateException("Realm file not found: " + realmFile);
        }
        GenericContainer<?> keycloak = new GenericContainer<>(IMAGE)
                .withCommand("start-dev", "--import-realm")
                .withCopyFileToContainer(MountableFile.forHostPath(realmFile),
                        "/opt/keycloak/data/import/myaward-realm.json")
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", ADMIN_USER)
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", ADMIN_PASSWORD)
                .withEnv("KC_HEALTH_ENABLED", "true")
                .withExposedPorts(8080, 9000)
                .waitingFor(Wait.forHttp("/health/ready").forPort(9000).forStatusCode(200))
                .withStartupTimeout(Duration.ofMinutes(3));
        keycloak.start();
        container = keycloak;
        baseUrl = "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(8080);
        setBackendSecret();
    }

    private static void setBackendSecret() {
        try (Keycloak master = masterAdmin()) {
            ClientsResource clients = master.realm(REALM).clients();
            List<ClientRepresentation> found = clients.findByClientId("myaward-backend");
            if (found.isEmpty()) {
                throw new IllegalStateException("Client myaward-backend not found: was the realm imported?");
            }
            ClientRepresentation backend = found.get(0);
            backend.setSecret(BACKEND_SECRET);
            clients.get(backend.getId()).update(backend);
        }
    }

    private static String randomSecret() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

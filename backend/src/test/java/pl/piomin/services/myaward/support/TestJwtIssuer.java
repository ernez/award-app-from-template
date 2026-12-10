package pl.piomin.services.myaward.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * Plays the identity provider in tests: owns an RSA key, serves its key set over HTTP on an ephemeral port and
 * builds tokens, including deliberately broken ones. One instance per JVM, so Spring caches test contexts.
 */
public final class TestJwtIssuer {

    public static final String AUDIENCE = "myaward-api";

    private static final TestJwtIssuer INSTANCE = new TestJwtIssuer();

    private final RSAKey signingKey;
    private final RSAKey foreignKey;
    private final String issuer;
    private final String jwkSetUri;

    private TestJwtIssuer() {
        try {
            this.signingKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
            this.foreignKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            byte[] jwks = new JWKSet(signingKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/certs", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jwks.length);
                exchange.getResponseBody().write(jwks);
                exchange.close();
            });
            server.setExecutor(null);
            server.start();
            String base = "http://localhost:" + server.getAddress().getPort();
            this.issuer = base + "/realms/myaward";
            this.jwkSetUri = base + "/certs";
        } catch (JOSEException | IOException e) {
            throw new IllegalStateException("Could not start the test token issuer", e);
        }
    }

    /** Points the resource server of the test context at this issuer. */
    public static void register(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", () -> INSTANCE.jwkSetUri);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> INSTANCE.issuer);
        registry.add("spring.security.oauth2.resourceserver.jwt.audiences", () -> AUDIENCE);
    }

    public static String issuer() {
        return INSTANCE.issuer;
    }

    /** Starts a token that is valid for ten minutes, for audience myaward-api, subject {@code user-1}, no roles. */
    public static TokenBuilder token() {
        return INSTANCE.new TokenBuilder();
    }

    /** A valid bearer token with the given realm roles. */
    public static String tokenWithRoles(String... roles) {
        return token().roles(roles).build();
    }

    public final class TokenBuilder {

        private String subject = "user-1";
        private final Map<String, Object> claims = new LinkedHashMap<>();
        private List<String> audience = new ArrayList<>(List.of(AUDIENCE));
        private String tokenIssuer = issuer;
        private Instant expiresAt = Instant.now().plus(Duration.ofMinutes(10));
        private Instant notBefore;
        private boolean foreignSignature;
        private boolean unsigned;

        public TokenBuilder subject(String value) {
            this.subject = value;
            return this;
        }

        public TokenBuilder name(String value) {
            return claim("name", value);
        }

        public TokenBuilder preferredUsername(String value) {
            return claim("preferred_username", value);
        }

        public TokenBuilder email(String value) {
            return claim("email", value);
        }

        public TokenBuilder claim(String name, Object value) {
            claims.put(name, value);
            return this;
        }

        /** Sets {@code realm_access.roles}; without this call the token has no {@code realm_access} claim. */
        public TokenBuilder roles(String... roles) {
            claims.put("realm_access", Map.of("roles", List.of(roles)));
            return this;
        }

        public TokenBuilder audience(String... values) {
            this.audience = new ArrayList<>(List.of(values));
            return this;
        }

        public TokenBuilder noAudience() {
            this.audience = List.of();
            return this;
        }

        public TokenBuilder issuer(String value) {
            this.tokenIssuer = value;
            return this;
        }

        public TokenBuilder expiresAt(Instant value) {
            this.expiresAt = value;
            return this;
        }

        public TokenBuilder notBefore(Instant value) {
            this.notBefore = value;
            return this;
        }

        /** Signs with a key the resource server does not know (same key id). */
        public TokenBuilder signedByForeignKey() {
            this.foreignSignature = true;
            return this;
        }

        /** Produces an {@code alg: none} token. */
        public TokenBuilder unsigned() {
            this.unsigned = true;
            return this;
        }

        public String build() {
            JWTClaimsSet.Builder set = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .issuer(tokenIssuer)
                    .issueTime(new Date())
                    .expirationTime(Date.from(expiresAt))
                    .jwtID(UUID.randomUUID().toString());
            if (!audience.isEmpty()) {
                set.audience(audience);
            }
            if (notBefore != null) {
                set.notBeforeTime(Date.from(notBefore));
            }
            claims.forEach(set::claim);
            try {
                if (unsigned) {
                    return new PlainJWT(set.build()).serialize();
                }
                RSAKey key = foreignSignature ? foreignKey : signingKey;
                SignedJWT jwt = new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), set.build());
                jwt.sign(new RSASSASigner(key));
                return jwt.serialize();
            } catch (JOSEException e) {
                throw new IllegalStateException("Could not sign the test token", e);
            }
        }
    }
}

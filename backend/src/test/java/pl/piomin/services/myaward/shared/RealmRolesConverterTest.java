package pl.piomin.services.myaward.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class RealmRolesConverterTest {

    private static Jwt jwt(Map<String, Object> claims) {
        Jwt.Builder builder = Jwt.withTokenValue("t").header("alg", "none").subject("s")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
        claims.forEach(builder::claim);
        return builder.build();
    }

    /** Spring Security 7 adds a FACTOR_BEARER authority to every bearer token; only the role authorities matter here. */
    private static List<String> authorities(Jwt jwt) {
        return RealmRolesConverter.create().convert(jwt).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).filter(a -> a.startsWith("ROLE_")).toList();
    }

    @Test
    void realmRoleBecomesPrefixedAuthority() {
        assertThat(authorities(jwt(Map.of("realm_access", Map.of("roles", List.of("admin"))))))
                .containsExactly("ROLE_admin");
    }

    @Test
    void severalRolesAreAllMapped() {
        assertThat(authorities(jwt(Map.of("realm_access", Map.of("roles", List.of("shopper", "customer"))))))
                .containsExactlyInAnyOrder("ROLE_shopper", "ROLE_customer");
    }

    @Test
    void missingRealmAccessGivesNoAuthorities() {
        assertThat(authorities(jwt(Map.of()))).isEmpty();
    }

    @Test
    void realmAccessWithoutRolesListGivesNoAuthorities() {
        assertThat(authorities(jwt(Map.of("realm_access", Map.of("other", "x"))))).isEmpty();
        assertThat(authorities(jwt(Map.of("realm_access", Map.of("roles", "admin"))))).isEmpty();
    }

    @Test
    void nonStringRoleEntriesAreSkipped() {
        assertThat(authorities(jwt(Map.of("realm_access", Map.of("roles", List.of(1, "admin"))))))
                .containsExactly("ROLE_admin");
    }
}

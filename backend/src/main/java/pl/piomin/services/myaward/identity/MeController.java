package pl.piomin.services.myaward.identity;

import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RestController;
import pl.piomin.services.myaward.shared.Role;
import pl.piomin.services.myaward.shared.api.MeApi;
import pl.piomin.services.myaward.shared.api.model.MeResponse;

/** {@code GET /api/me}: the caller's profile, derived from the validated token and never from the database row. */
@RestController
public class MeController implements MeApi {

    private final AppUserService appUserService;

    public MeController(AppUserService appUserService) {
        this.appUserService = appUserService;
    }

    @Override
    public ResponseEntity<MeResponse> getMe() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            throw new AccessDeniedException("A bearer token is required");
        }
        Jwt jwt = token.getToken();
        String subject = jwt.getSubject();
        String email = jwt.getClaimAsString("email");
        String displayName = displayName(jwt, subject);

        appUserService.recordSeen(subject, email, displayName);

        MeResponse response = new MeResponse(subject, displayName, roles(jwt));
        response.setEmail(email);
        return ResponseEntity.ok(response);
    }

    private static String displayName(Jwt jwt, String subject) {
        for (String claim : List.of("name", "preferred_username", "email")) {
            String value = jwt.getClaimAsString(claim);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return subject;
    }

    /** The realm roles of the token that are one of the four platform roles; unknown values are dropped. */
    private static List<String> roles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> values)) {
            return List.of();
        }
        return values.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .map(Role::fromClaim)
                .flatMap(java.util.Optional::stream)
                .map(Role::claim)
                .distinct()
                .toList();
    }
}

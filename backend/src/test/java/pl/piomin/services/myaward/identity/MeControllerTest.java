package pl.piomin.services.myaward.identity;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MeController.class)
class MeControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AppUserService appUserService;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @Test
    void nameClaimIsPreferred() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-1").claim("name", "Full Name")
                        .claim("preferred_username", "login").claim("email", "a@b.test"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Full Name"));
        verify(appUserService).recordSeen("sub-1", "a@b.test", "Full Name");
    }

    @Test
    void aLongNameClaimStillAnswers200AndIsReturnedInFull() throws Exception {
        String longName = "A".repeat(300) + " " + "B".repeat(300);

        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-long").claim("name", longName))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value(longName));
        verify(appUserService).recordSeen("sub-long", null, longName);
    }

    @Test
    void displayNameFallsBackToPreferredUsername() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-2")
                        .claim("preferred_username", "login").claim("email", "a@b.test"))))
                .andExpect(jsonPath("$.displayName").value("login"));
    }

    @Test
    void displayNameFallsBackToEmail() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-3").claim("email", "a@b.test"))))
                .andExpect(jsonPath("$.displayName").value("a@b.test"));
    }

    @Test
    void displayNameFallsBackToSubject() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-4"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("sub-4"));
    }

    @Test
    void blankNameClaimIsSkipped() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-5").claim("name", " ")
                        .claim("preferred_username", "login"))))
                .andExpect(jsonPath("$.displayName").value("login"));
    }

    @Test
    void unknownRealmRolesAreDroppedAndDuplicatesCollapsed() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-6").claim("realm_access",
                        Map.of("roles", List.of("shopper", "offline_access", "shopper", 7))))))
                .andExpect(jsonPath("$.roles.length()").value(1))
                .andExpect(jsonPath("$.roles[0]").value("shopper"));
    }

    @Test
    void missingRealmAccessGivesEmptyRoles() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-7"))))
                .andExpect(jsonPath("$.roles.length()").value(0));
    }

    @Test
    void realmAccessWithoutRolesListGivesEmptyRoles() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-8").claim("realm_access", Map.of("x", 1)))))
                .andExpect(jsonPath("$.roles.length()").value(0));
    }

    @Test
    void absentEmailIsOmittedFromTheBody() throws Exception {
        mockMvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("sub-9"))))
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    @WithMockUser
    void callerWithoutABearerTokenIsRefusedAndNothingIsRecorded() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isForbidden());
        verify(appUserService, never()).recordSeen(Mockito.any(), Mockito.any(), Mockito.any());
    }
}

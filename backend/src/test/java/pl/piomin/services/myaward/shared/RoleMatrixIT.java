package pl.piomin.services.myaward.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import pl.piomin.services.myaward.identity.MeController;
import pl.piomin.services.myaward.shared.api.MeApi;
import pl.piomin.services.myaward.support.PostgresContainerConfig;
import pl.piomin.services.myaward.support.RoleProbeConfig;
import pl.piomin.services.myaward.support.TestJwtIssuer;
import pl.piomin.services.testprobe.api.ProbeApi;

/** Six token kinds against /api/me and the four role-prefixed probe routes, all served by generated interfaces. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresContainerConfig.class, RoleProbeConfig.class})
class RoleMatrixIT {

    private static final Map<String, String> ROUTE_ROLE = Map.of(
            "/api/admin/probe", "admin",
            "/api/company/probe", "company",
            "/api/shopper/probe", "shopper",
            "/api/customer/probe", "customer");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ApplicationContext context;

    static Stream<Arguments> matrix() {
        // token kind -> token (null = no Authorization header)
        Map<String, String> tokens = new java.util.LinkedHashMap<>();
        tokens.put("admin", TestJwtIssuer.tokenWithRoles("admin"));
        tokens.put("company", TestJwtIssuer.tokenWithRoles("company"));
        tokens.put("shopper", TestJwtIssuer.tokenWithRoles("shopper"));
        tokens.put("customer", TestJwtIssuer.tokenWithRoles("customer"));
        tokens.put("emptyRoles", TestJwtIssuer.tokenWithRoles());
        tokens.put("noRealmAccess", TestJwtIssuer.token().build());
        tokens.put("noToken", null);

        List<Arguments> rows = new ArrayList<>();
        tokens.forEach((kind, token) -> {
            rows.add(Arguments.of(kind, token, "/api/me", token == null ? 401 : 200));
            ROUTE_ROLE.forEach((path, role) -> {
                int expected = token == null ? 401 : kind.equals(role) ? 200 : 403;
                rows.add(Arguments.of(kind, token, path, expected));
            });
        });
        return rows.stream();
    }

    @ParameterizedTest(name = "{0} token on {2} gives {3}")
    @MethodSource("matrix")
    void rolesDecideWhoReachesWhat(String kind, String token, String path, int expectedStatus) throws Exception {
        var request = get(path);
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        int status = mockMvc.perform(request).andReturn().getResponse().getStatus();
        assertThat(status).isEqualTo(expectedStatus);
    }

    @Test
    void theMatrixRunsAgainstControllersOfGeneratedInterfaces() {
        assertThat(context.getBeansOfType(ProbeApi.class)).isNotEmpty();
        assertThat(context.getBean(MeController.class)).isInstanceOf(MeApi.class);
        assertThat(ProbeApi.class.getPackageName()).isEqualTo("pl.piomin.services.testprobe.api");
    }
}

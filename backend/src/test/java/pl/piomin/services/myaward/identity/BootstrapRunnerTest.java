package pl.piomin.services.myaward.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import pl.piomin.services.myaward.identity.BootstrapProperties.Account;
import pl.piomin.services.myaward.identity.IdentityAdmin.EnsureResult;
import pl.piomin.services.myaward.shared.Role;

/** The bootstrap rules without Docker: a recording fake stands in for the identity provider. */
class BootstrapRunnerTest {

    // Test-only values built at runtime, never literals of a credential.
    private static final String PASSWORD_A = "a".repeat(8) + "-" + System.nanoTime();
    private static final String PASSWORD_B = "b".repeat(8) + "-" + System.nanoTime();
    private static final String PASSWORD_C = "c".repeat(8) + "-" + System.nanoTime();

    private static final Account NONE = new Account(null, null, null);

    private final FakeIdentityAdmin admin = new FakeIdentityAdmin();

    @Test
    void nothingConfiguredMakesNoCall() {
        run(new BootstrapProperties(true, NONE, NONE, NONE));

        assertThat(admin.calls).isEmpty();
    }

    @Test
    void onlyAdminConfiguredMakesOneCallWithExactlyAdmin() {
        run(new BootstrapProperties(true, account("admin@example.test", PASSWORD_A), NONE, NONE));

        assertThat(admin.calls).hasSize(1);
        assertThat(admin.calls.get(0).roles()).containsExactly(Role.ADMIN);
        assertThat(admin.calls.get(0).email()).isEqualTo("admin@example.test");
        assertThat(admin.calls.get(0).displayName()).isEqualTo("Bootstrap Admin");
    }

    @Test
    void allThreeConfiguredMakeThreeCallsAndNeverCustomer() {
        run(new BootstrapProperties(true,
                account("admin@example.test", PASSWORD_A),
                account("company@example.test", PASSWORD_B),
                account("shopper@example.test", PASSWORD_C)));

        assertThat(admin.calls).extracting(Call::roles)
                .containsExactly(Set.of(Role.ADMIN), Set.of(Role.COMPANY), Set.of(Role.SHOPPER));
        assertThat(admin.calls).flatExtracting(call -> List.copyOf(call.roles())).doesNotContain(Role.CUSTOMER);
        assertThat(admin.calls).extracting(Call::displayName)
                .containsExactly("Bootstrap Admin", "Bootstrap Company", "Bootstrap Shopper");
    }

    @Test
    void configuredNameOverridesTheDefault() {
        run(new BootstrapProperties(true, new Account("admin@example.test", PASSWORD_A, "Ada Admin"), NONE, NONE));

        assertThat(admin.calls.get(0).displayName()).isEqualTo("Ada Admin");
    }

    @Test
    void disabledBootstrapMakesNoCallEvenWithEveryAccountConfigured() {
        run(new BootstrapProperties(false,
                account("admin@example.test", PASSWORD_A),
                account("company@example.test", PASSWORD_B),
                account("shopper@example.test", PASSWORD_C)));

        assertThat(admin.calls).isEmpty();
    }

    @Test
    void theFlagDefaultsToDisabledWhenOnlyAccountVariablesAreSet() {
        Map<String, String> accountsOnly = Map.of(
                "myaward.bootstrap.admin.email", "admin@example.test",
                "myaward.bootstrap.admin.password", PASSWORD_A);

        BootstrapProperties bound = bind(accountsOnly);

        assertThat(bound.enabled()).isFalse();
        assertThat(bound.hasAnyAccount()).isTrue();
        run(bound);
        assertThat(admin.calls).isEmpty();
    }

    @Test
    void theFlagEnablesTheBootstrapOnlyWhenExplicitlyTrue() {
        Map<String, String> enabled = Map.of(
                "myaward.bootstrap.enabled", "true",
                "myaward.bootstrap.admin.email", "admin@example.test",
                "myaward.bootstrap.admin.password", PASSWORD_A);

        run(bind(enabled));

        assertThat(admin.calls).hasSize(1);
        assertThat(bind(Map.of("myaward.bootstrap.enabled", "false")).enabled()).isFalse();
    }

    @Test
    void anExistingAccountThatTheBackendDidNotCreateStopsStartupNamingTheRoleButNotTheEmailOrPassword() {
        admin.failure = new UnmanagedAccountException();
        BootstrapProperties properties = new BootstrapProperties(true, account("admin@example.test", PASSWORD_A), NONE, NONE);

        assertThatThrownBy(() -> run(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("admin")
                .hasMessageContaining("was not created by the backend")
                .hasMessageNotContaining("admin@example.test")
                .hasMessageNotContaining(PASSWORD_A)
                .hasNoCause();
    }

    @Test
    void secondRunWhereEverythingIsUnchangedDoesNotFail() {
        admin.result = EnsureResult.UNCHANGED;

        assertThatCode(() -> run(new BootstrapProperties(true, account("admin@example.test", PASSWORD_A), NONE, NONE)))
                .doesNotThrowAnyException();
        assertThat(admin.calls).hasSize(1);
    }

    @Test
    void emailWithoutPasswordIsRefusedNamingTheRole() {
        assertRefused(new BootstrapProperties(true, NONE, new Account("company@example.test", null, null), NONE), "company");
    }

    @Test
    void passwordWithoutEmailIsRefusedNamingTheRole() {
        assertRefused(new BootstrapProperties(true, NONE, NONE, new Account(null, PASSWORD_C, null)), "shopper");
    }

    @Test
    void passwordOfElevenCharactersIsRefused() {
        String elevenChars = PASSWORD_B.substring(0, 11);

        assertRefused(new BootstrapProperties(true, account("admin@example.test", elevenChars), NONE, NONE), "admin", elevenChars);
    }

    @Test
    void passwordOfTwelveCharactersIsAccepted() {
        run(new BootstrapProperties(true, account("admin@example.test", PASSWORD_C.substring(0, 12)), NONE, NONE));

        assertThat(admin.calls).hasSize(1);
    }

    @Test
    void emailWithoutAtSignIsRefused() {
        assertRefused(new BootstrapProperties(true, account("not-an-email", PASSWORD_A), NONE, NONE), "admin");
    }

    @Test
    void oneEmailForTwoRolesIsRefusedEvenWhenTheCaseDiffers() {
        BootstrapProperties properties = new BootstrapProperties(true,
                account("same@example.test", PASSWORD_A), account("SAME@example.test", PASSWORD_B), NONE);

        assertRefused(properties, "admin");
        assertRefused(properties, "company");
    }

    @Test
    void misconfigurationCreatesNothingEvenWhenAnEarlierRoleIsValid() {
        BootstrapProperties properties = new BootstrapProperties(true,
                account("admin@example.test", PASSWORD_A), new Account("company@example.test", null, null), NONE);

        assertRefused(properties, "company");
        assertThat(admin.calls).isEmpty();
    }

    @Test
    void failureOfTheIdentityProviderIsWrappedWithoutPasswordOrCauseMessage() {
        String causeMessage = "provider said: password " + PASSWORD_A + " rejected";
        admin.failure = new IdentityAdminException(causeMessage, 500);
        BootstrapProperties properties = new BootstrapProperties(true, account("admin@example.test", PASSWORD_A), NONE, NONE);

        assertThatThrownBy(() -> run(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("admin")
                .hasMessageContaining("IdentityAdminException")
                .hasMessageNotContaining(PASSWORD_A)
                .hasMessageNotContaining("provider said")
                .hasNoCause();
    }

    @Test
    void propertiesToStringMasksThePasswordAndTheEmail() {
        BootstrapProperties properties = new BootstrapProperties(true,
                account("admin@example.test", PASSWORD_A), account("company@example.test", PASSWORD_B), NONE);

        assertThat(properties.toString())
                .doesNotContain(PASSWORD_A)
                .doesNotContain(PASSWORD_B)
                .doesNotContain("admin@example.test")
                .contains("password=***");
        assertThat(new Account("admin@example.test", PASSWORD_A, "Ada").toString())
                .doesNotContain(PASSWORD_A)
                .contains("password=***");
    }

    private static BootstrapProperties bind(Map<String, String> source) {
        return new Binder(new MapConfigurationPropertySource(source)).bindOrCreate("myaward.bootstrap", BootstrapProperties.class);
    }

    private void run(BootstrapProperties properties) {
        new BootstrapRunner(admin, properties).run(new DefaultApplicationArguments());
    }

    private void assertRefused(BootstrapProperties properties, String role, String... secrets) {
        var assertion = assertThatThrownBy(() -> run(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(role)
                .hasMessageNotContaining(PASSWORD_A)
                .hasMessageNotContaining(PASSWORD_B)
                .hasMessageNotContaining(PASSWORD_C);
        for (String secret : secrets) {
            assertion.hasMessageNotContaining(secret);
        }
    }

    private static Account account(String email, String password) {
        return new Account(email, password, null);
    }

    private record Call(String email, String displayName, Set<Role> roles) { }

    private static final class FakeIdentityAdmin implements IdentityAdmin {

        final List<Call> calls = new ArrayList<>();
        EnsureResult result = EnsureResult.CREATED;
        RuntimeException failure;

        @Override
        public EnsureResult ensureUser(String email, String displayName, String initialPassword, Set<Role> roles) {
            if (failure != null) {
                throw failure;
            }
            calls.add(new Call(email, displayName, roles));
            return result;
        }

        @Override
        public Optional<Set<Role>> findRoles(String email) {
            return Optional.empty();
        }
    }
}

package pl.piomin.services.myaward.identity;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import pl.piomin.services.myaward.identity.BootstrapProperties.Account;
import pl.piomin.services.myaward.identity.IdentityAdmin.EnsureResult;
import pl.piomin.services.myaward.shared.Role;

/**
 * Creates the first Admin, Company and Shopper users from environment variables so that someone can sign in before
 * any invite flow exists. Idempotent: a user this runner created earlier keeps its password and only has its roles
 * reconciled. A role whose email and password are both unset is skipped.
 *
 * <p>An account that already exists under a bootstrap email but was not created by the backend (for example a
 * self-registered one) is never elevated: startup fails and names the role. The bootstrap also does nothing unless
 * {@code myaward.bootstrap.enabled} is {@code true}, which the local stack sets and a real environment does not.
 *
 * <p>This is the local and development bootstrap, to be replaced by the Phase 2 admin flow. A production deployment
 * must not rely on it (see docs/PILOT-READINESS.md). It never creates a customer: customers register themselves.
 *
 * <p>Every account is validated before the first call, so a misconfiguration creates nothing. Neither a password
 * nor the message of a failed client call is ever logged or put into an exception.
 */
@Component
@EnableConfigurationProperties(BootstrapProperties.class)
public class BootstrapRunner implements ApplicationRunner {

    static final int MIN_PASSWORD_LENGTH = 12;

    private static final Logger log = LoggerFactory.getLogger(BootstrapRunner.class);

    private final IdentityAdmin identityAdmin;
    private final BootstrapProperties properties;

    public BootstrapRunner(IdentityAdmin identityAdmin, BootstrapProperties properties) {
        this.identityAdmin = identityAdmin;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            if (properties.hasAnyAccount()) {
                log.warn("Bootstrap: accounts are configured but myaward.bootstrap.enabled is not true, nothing created");
            }
            return;
        }
        Map<Role, Account> configured = new LinkedHashMap<>();
        Map<Role, Account> all = new LinkedHashMap<>();
        all.put(Role.ADMIN, properties.admin());
        all.put(Role.COMPANY, properties.company());
        all.put(Role.SHOPPER, properties.shopper());
        all.forEach((role, account) -> {
            if (account.isUnset()) {
                log.info("Bootstrap: role {} is not configured, skipped", role.claim());
            } else {
                configured.put(role, account);
            }
        });

        validate(configured);

        configured.forEach((role, account) -> {
            EnsureResult result;
            try {
                result = identityAdmin.ensureUser(account.email(), account.name(), account.password(), Set.of(role));
            } catch (UnmanagedAccountException e) {
                throw new IllegalStateException("Bootstrap refused for role " + role.claim()
                        + ": an account with that email already exists and was not created by the backend; "
                        + "it was left unchanged. Delete it or choose another email");
            } catch (RuntimeException e) {
                throw new IllegalStateException(
                        "Bootstrap failed for role " + role.claim() + " (" + e.getClass().getSimpleName() + ")");
            }
            log.info("Bootstrap: role {} user {} {}", role.claim(), account.maskedEmail(), result);
        });
    }

    private static void validate(Map<Role, Account> configured) {
        Map<String, Role> emails = new LinkedHashMap<>();
        configured.forEach((role, account) -> {
            String name = role.claim();
            if (isBlank(account.email()) || isBlank(account.password())) {
                throw new IllegalStateException(
                        "Bootstrap role " + name + " needs both an email and a password, or neither");
            }
            if (!account.email().contains("@")) {
                throw new IllegalStateException("Bootstrap role " + name + " has an email without @");
            }
            if (account.password().length() < MIN_PASSWORD_LENGTH) {
                throw new IllegalStateException("Bootstrap role " + name + " has a password shorter than "
                        + MIN_PASSWORD_LENGTH + " characters");
            }
            Role other = emails.putIfAbsent(account.email().trim().toLowerCase(Locale.ROOT), role);
            if (other != null) {
                throw new IllegalStateException("Bootstrap roles " + other.claim() + " and " + name
                        + " share one email; each role needs its own");
            }
        });
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

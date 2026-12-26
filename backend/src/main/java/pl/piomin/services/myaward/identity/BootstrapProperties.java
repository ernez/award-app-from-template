package pl.piomin.services.myaward.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Credentials of the first users, from the environment only ({@code MYAWARD_BOOTSTRAP_ADMIN_EMAIL},
 * {@code ..._PASSWORD}, {@code ..._NAME} and the same for {@code COMPANY} and {@code SHOPPER}; relaxed binding maps
 * them here, so {@code application.yml} holds no placeholder). A role with neither email nor password is skipped.
 *
 * <p>{@code MYAWARD_BOOTSTRAP_ENABLED} must be {@code true} for the bootstrap to do anything. It defaults to
 * {@code false}, so a stray set of account variables in a real environment creates nothing.
 */
@ConfigurationProperties("myaward.bootstrap")
public record BootstrapProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue Account admin,
        @DefaultValue Account company,
        @DefaultValue Account shopper) {

    public BootstrapProperties {
        admin = named(admin, "Bootstrap Admin");
        company = named(company, "Bootstrap Company");
        shopper = named(shopper, "Bootstrap Shopper");
    }

    /** True when at least one role has an email or a password configured. */
    public boolean hasAnyAccount() {
        return !admin.isUnset() || !company.isUnset() || !shopper.isUnset();
    }

    private static Account named(Account account, String defaultName) {
        Account source = account == null ? new Account(null, null, null) : account;
        if (source.name() != null && !source.name().isBlank()) {
            return source;
        }
        return new Account(source.email(), source.password(), defaultName);
    }

    /** One bootstrap user; the password never appears in {@link #toString()}. */
    public record Account(String email, String password, String name) {

        /** True when neither an email nor a password is set. */
        public boolean isUnset() {
            return isBlank(email) && isBlank(password);
        }

        /** The email with its local part masked (first character only), for logs and messages. */
        public String maskedEmail() {
            if (isBlank(email)) {
                return "(none)";
            }
            int at = email.indexOf('@');
            if (at <= 0) {
                return "***";
            }
            return email.charAt(0) + "***" + email.substring(at);
        }

        @Override
        public String toString() {
            return "Account[email=" + maskedEmail() + ", password=***, name=" + name + "]";
        }

        private static boolean isBlank(String value) {
            return value == null || value.isBlank();
        }
    }
}

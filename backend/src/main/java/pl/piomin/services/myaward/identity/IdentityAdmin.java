package pl.piomin.services.myaward.identity;

import java.util.Optional;
import java.util.Set;
import pl.piomin.services.myaward.shared.Role;

/**
 * Port to the identity provider's user administration. The rest of the backend (the bootstrap, later the admin and
 * invite flows) depends only on this interface; the Keycloak admin client is confined to one adapter so it can be
 * replaced by plain REST calls without touching callers or tests.
 */
public interface IdentityAdmin {

    /** What {@link #ensureUser} did. */
    enum EnsureResult {
        /** The user did not exist and was created with the given password and roles. */
        CREATED,
        /** The user was created earlier by this port and only its role mappings were changed. */
        ROLES_RECONCILED,
        /** The user existed and already held exactly the requested roles. */
        UNCHANGED
    }

    /**
     * Makes sure one user exists for the email and holds exactly the given application roles.
     *
     * <p>Idempotent on the lower-cased email. Roles are exact: the user ends up with precisely these application
     * roles and no others, in particular a staff user never also holds {@link Role#CUSTOMER}. The password applies
     * only when the user is created; an existing user's password is never changed.
     *
     * <p>Only an account that this port created earlier is ever reconciled. An account that exists under the email but
     * was not created by this port (a self-registered customer, or a pre-registration of a staff email) is refused
     * with {@link UnmanagedAccountException}: no role is granted or removed and the password is untouched.
     *
     * @throws IllegalArgumentException when the email has no {@code @}, the roles are empty or the password is blank
     * @throws UnmanagedAccountException when an account with the email exists that this port did not create
     * @throws IdentityAdminException   when the identity provider refuses or cannot be reached
     */
    EnsureResult ensureUser(String email, String displayName, String initialPassword, Set<Role> roles);

    /**
     * The application roles the user effectively holds, or empty when no user has this email. The identity
     * provider's built-in roles are ignored.
     *
     * @throws IdentityAdminException when the identity provider refuses or cannot be reached
     */
    Optional<Set<Role>> findRoles(String email);
}

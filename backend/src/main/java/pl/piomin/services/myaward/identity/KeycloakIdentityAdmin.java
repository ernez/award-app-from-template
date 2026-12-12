package pl.piomin.services.myaward.identity;

import jakarta.annotation.PreDestroy;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.core.Response;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.keycloak.OAuth2Constants;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.ClientBuilderWrapper;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.RoleScopeResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import pl.piomin.services.myaward.shared.Role;

/**
 * The {@link IdentityAdmin} adapter over the Keycloak admin client; the only class that touches it.
 *
 * <p>The client is built on first use, so a backend with no Keycloak (or no admin secret) still starts. Every
 * failure surfaces as an {@link IdentityAdminException} that carries only the operation name and the HTTP status,
 * never the client's own message and never the cause.
 */
@Component
@EnableConfigurationProperties(KeycloakAdminProperties.class)
public class KeycloakIdentityAdmin implements IdentityAdmin {

    private static final String NO_LAST_NAME = "-";

    /**
     * Realm group whose members are the accounts this adapter created. Only members are ever reconciled: an account
     * that exists under the same email without this membership (a self-registered customer, or an attacker's
     * pre-registration of a staff email) is refused, never elevated and never stripped of its roles.
     */
    static final String PROVISIONED_GROUP = "backend-provisioned";

    /** Bounds for one admin call: an unresponsive Keycloak must fail startup and requests, never hang them (WR-05). */
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

    private final KeycloakAdminProperties properties;
    private final Duration connectTimeout;
    private final Duration readTimeout;
    private Keycloak client;

    @Autowired
    public KeycloakIdentityAdmin(KeycloakAdminProperties properties) {
        this(properties, CONNECT_TIMEOUT, READ_TIMEOUT);
    }

    KeycloakIdentityAdmin(KeycloakAdminProperties properties, Duration connectTimeout, Duration readTimeout) {
        this.properties = properties;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
    }

    @Override
    public EnsureResult ensureUser(String email, String displayName, String initialPassword, Set<Role> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("At least one role is required");
        }
        if (email == null || !email.contains("@")) {
            throw new IllegalArgumentException("The email must contain @");
        }
        if (initialPassword == null || initialPassword.isBlank()) {
            throw new IllegalArgumentException("An initial password is required");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return call("ensure user", () -> {
            RealmResource realm = realm();
            boolean created = false;
            Optional<UserRepresentation> user = findUser(realm, normalized);
            if (user.isEmpty()) {
                created = create(realm, normalized, displayName, initialPassword);
                user = findUser(realm, normalized);
            }
            String id = user.orElseThrow(() -> new IdentityAdminException("Keycloak ensure user failed")).getId();
            if (created) {
                markProvisioned(realm, id);
            } else if (!isProvisioned(realm, id)) {
                // Nothing has been changed yet: no role, no password, no group membership.
                throw new UnmanagedAccountException();
            }
            boolean changed = reconcileRoles(realm, id, roles);
            if (created) {
                return EnsureResult.CREATED;
            }
            return changed ? EnsureResult.ROLES_RECONCILED : EnsureResult.UNCHANGED;
        });
    }

    @Override
    public Optional<Set<Role>> findRoles(String email) {
        if (email == null || !email.contains("@")) {
            throw new IllegalArgumentException("The email must contain @");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return call("find roles", () -> {
            RealmResource realm = realm();
            return findUser(realm, normalized).map(user -> {
                Set<Role> held = EnumSet.noneOf(Role.class);
                for (RoleRepresentation role : realm.users().get(user.getId()).roles().realmLevel().listEffective()) {
                    Role.fromClaim(role.getName()).ifPresent(held::add);
                }
                return held;
            });
        });
    }

    @PreDestroy
    synchronized void close() {
        if (client != null) {
            client.close();
            client = null;
        }
    }

    private boolean isProvisioned(RealmResource realm, String userId) {
        for (GroupRepresentation group : realm.users().get(userId).groups()) {
            if (PROVISIONED_GROUP.equals(group.getName())) {
                return true;
            }
        }
        return false;
    }

    /** Adds the new user to the provisioned group; when that fails the user is removed again, never left unmarked. */
    private void markProvisioned(RealmResource realm, String userId) {
        try {
            realm.users().get(userId).joinGroup(provisionedGroupId(realm));
        } catch (RuntimeException e) {
            try (Response ignored = realm.users().delete(userId)) {
                // best effort: an unmarked leftover is refused on the next run, never elevated
            } catch (RuntimeException ignoredToo) {
                // the original failure is the one to report
            }
            throw e;
        }
    }

    private String provisionedGroupId(RealmResource realm) {
        for (GroupRepresentation group : realm.groups().groups(PROVISIONED_GROUP, true, 0, 10, true)) {
            if (PROVISIONED_GROUP.equals(group.getName())) {
                return group.getId();
            }
        }
        GroupRepresentation group = new GroupRepresentation();
        group.setName(PROVISIONED_GROUP);
        try (Response response = realm.groups().add(group)) {
            int status = response.getStatus();
            if (status != Response.Status.CREATED.getStatusCode() && status != Response.Status.CONFLICT.getStatusCode()) {
                throw new IdentityAdminException("Keycloak create group failed", status);
            }
        }
        for (GroupRepresentation found : realm.groups().groups(PROVISIONED_GROUP, true, 0, 10, true)) {
            if (PROVISIONED_GROUP.equals(found.getName())) {
                return found.getId();
            }
        }
        throw new IdentityAdminException("Keycloak create group failed");
    }

    private boolean create(RealmResource realm, String email, String displayName, String password) {
        String[] names = splitName(displayName, email);
        CredentialRepresentation credential = new CredentialRepresentation();
        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setValue(password);
        credential.setTemporary(false);

        UserRepresentation user = new UserRepresentation();
        user.setUsername(email);
        user.setEmail(email);
        user.setEnabled(true);
        user.setEmailVerified(true);
        user.setFirstName(names[0]);
        user.setLastName(names[1]);
        user.setCredentials(List.of(credential));

        try (Response response = realm.users().create(user)) {
            int status = response.getStatus();
            if (status == Response.Status.CREATED.getStatusCode()) {
                return true;
            }
            if (status == Response.Status.CONFLICT.getStatusCode()) {
                return false;
            }
            throw new IdentityAdminException("Keycloak create user failed", status);
        }
    }

    /**
     * Makes the direct realm role mappings hold exactly the requested application roles: removes the realm's
     * default-roles composite (it carries {@code customer}), removes other application roles and adds the missing
     * ones. Returns whether anything changed.
     */
    private boolean reconcileRoles(RealmResource realm, String userId, Set<Role> wanted) {
        RoleScopeResource mappings = realm.users().get(userId).roles().realmLevel();
        String defaultRole = "default-roles-" + properties.realm();
        List<RoleRepresentation> toRemove = new ArrayList<>();
        Set<Role> held = EnumSet.noneOf(Role.class);
        for (RoleRepresentation mapped : mappings.listAll()) {
            Optional<Role> application = Role.fromClaim(mapped.getName());
            if (defaultRole.equals(mapped.getName())) {
                toRemove.add(mapped);
            } else if (application.isPresent() && !wanted.contains(application.get())) {
                toRemove.add(mapped);
            } else if (application.isPresent()) {
                held.add(application.get());
            }
        }
        List<RoleRepresentation> toAdd = new ArrayList<>();
        for (Role role : wanted) {
            if (!held.contains(role)) {
                toAdd.add(realm.roles().get(role.claim()).toRepresentation());
            }
        }
        if (!toRemove.isEmpty()) {
            mappings.remove(toRemove);
        }
        if (!toAdd.isEmpty()) {
            mappings.add(toAdd);
        }
        return !toRemove.isEmpty() || !toAdd.isEmpty();
    }

    private static Optional<UserRepresentation> findUser(RealmResource realm, String email) {
        return realm.users().searchByEmail(email, true).stream()
                .filter(user -> email.equalsIgnoreCase(user.getEmail()))
                .findFirst();
    }

    /** First name up to the first space, the rest as last name; the realm profile needs both to let a user sign in. */
    private static String[] splitName(String displayName, String email) {
        String name = displayName == null || displayName.isBlank() ? email.substring(0, email.indexOf('@')) : displayName.trim();
        int space = name.indexOf(' ');
        if (space < 0) {
            return new String[] {name, NO_LAST_NAME};
        }
        return new String[] {name.substring(0, space), name.substring(space + 1).trim()};
    }

    private RealmResource realm() {
        return client().realm(properties.realm());
    }

    private synchronized Keycloak client() {
        if (client == null) {
            if (isBlank(properties.clientSecret())) {
                throw new IdentityAdminException("Keycloak admin client secret is not configured");
            }
            if (isBlank(properties.adminUrl()) || isBlank(properties.realm()) || isBlank(properties.clientId())) {
                throw new IdentityAdminException("Keycloak admin url, realm or client id is not configured");
            }
            Client http = ClientBuilderWrapper.create(null, false)
                    .connectTimeout(connectTimeout.toMillis(), TimeUnit.MILLISECONDS)
                    .readTimeout(readTimeout.toMillis(), TimeUnit.MILLISECONDS)
                    .build();
            client = KeycloakBuilder.builder()
                    .resteasyClient(http)
                    .serverUrl(properties.adminUrl())
                    .realm(properties.realm())
                    .clientId(properties.clientId())
                    .clientSecret(properties.clientSecret())
                    .grantType(OAuth2Constants.CLIENT_CREDENTIALS)
                    .build();
        }
        return client;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static <T> T call(String operation, Supplier<T> action) {
        try {
            return action.get();
        } catch (IdentityAdminException e) {
            throw e;
        } catch (RuntimeException e) {
            // The client wraps an HTTP failure of the token call in a ProcessingException: look through the causes
            // for the status, but copy neither a message nor the cause into the exception.
            for (Throwable t = e; t != null; t = t.getCause()) {
                if (t instanceof WebApplicationException web && web.getResponse() != null) {
                    throw new IdentityAdminException("Keycloak " + operation + " failed", web.getResponse().getStatus());
                }
                if (t.getCause() == t) {
                    break;
                }
            }
            throw new IdentityAdminException("Keycloak " + operation + " failed (" + e.getClass().getSimpleName() + ")");
        }
    }
}

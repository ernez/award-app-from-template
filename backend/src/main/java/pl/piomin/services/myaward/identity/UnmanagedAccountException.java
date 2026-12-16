package pl.piomin.services.myaward.identity;

/**
 * An account with the requested email already exists in the identity provider but was not provisioned by the backend
 * (it is not a member of the backend-provisioned group). {@link IdentityAdmin#ensureUser} refuses to touch it: no role
 * is granted or removed and its password is left alone. The message never carries an email or a credential.
 */
public class UnmanagedAccountException extends IdentityAdminException {

    private static final long serialVersionUID = 1L;

    public UnmanagedAccountException() {
        super("Keycloak ensure user refused: an account with this email already exists and was not provisioned by the backend");
    }
}

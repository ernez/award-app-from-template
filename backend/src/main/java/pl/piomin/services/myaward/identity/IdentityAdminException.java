package pl.piomin.services.myaward.identity;

/**
 * An identity-provider call failed. The message names only the operation and the HTTP status; it never carries a
 * credential, and adapters do not chain the cause, because a client exception message can echo request details.
 */
public class IdentityAdminException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** HTTP status of the failed call, or 0 when there was none (not configured, network error). */
    private final int status;

    public IdentityAdminException(String message) {
        this(message, 0);
    }

    public IdentityAdminException(String message, int status) {
        super(message);
        this.status = status;
    }

    public int status() {
        return status;
    }
}

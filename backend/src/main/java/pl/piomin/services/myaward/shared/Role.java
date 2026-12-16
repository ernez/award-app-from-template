package pl.piomin.services.myaward.shared;

import java.util.Arrays;
import java.util.Optional;

/** The four realm roles of the platform; the claim value is the lowercase realm role name. */
public enum Role {
    ADMIN("admin"),
    COMPANY("company"),
    SHOPPER("shopper"),
    CUSTOMER("customer");

    private final String claim;

    Role(String claim) {
        this.claim = claim;
    }

    /** The realm role name as it appears in {@code realm_access.roles}. */
    public String claim() {
        return claim;
    }

    /** Returns the role for a claim value, or empty when the value is not one of the four roles. */
    public static Optional<Role> fromClaim(String value) {
        return Arrays.stream(values()).filter(role -> role.claim.equals(value)).findFirst();
    }
}

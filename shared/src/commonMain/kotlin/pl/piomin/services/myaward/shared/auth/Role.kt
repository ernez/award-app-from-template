package pl.piomin.services.myaward.shared.auth

/** The four realm roles of the product. [claim] is the lowercase realm role name found in tokens. */
enum class Role(val claim: String) {
    ADMIN("admin"),
    COMPANY("company"),
    SHOPPER("shopper"),
    CUSTOMER("customer"),
    ;

    companion object {
        /** The role for an exact [claim] match, or null for any other name. */
        fun fromClaim(claim: String): Role? = entries.firstOrNull { it.claim == claim }
    }
}

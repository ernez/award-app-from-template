package pl.piomin.services.myaward.shared.model

/**
 * The signed-in user as the server sees them (domain model; the UI never sees the generated DTO).
 * [email] is null when the token carries none. [roles] holds the raw role names the server
 * returned; Task 2 of this plan tightens it to the typed role set.
 */
data class Me(
    val subject: String,
    val displayName: String,
    val email: String?,
    val roles: Set<String>,
)

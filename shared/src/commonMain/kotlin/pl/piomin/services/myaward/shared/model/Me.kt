package pl.piomin.services.myaward.shared.model

import pl.piomin.services.myaward.shared.auth.Role

/**
 * The signed-in user as the server sees them (domain model; the UI never sees the generated DTO).
 * [email] is null when the token carries none. [roles] holds the known roles the server
 * returned; names outside the four known roles are dropped.
 */
data class Me(
    val subject: String,
    val displayName: String,
    val email: String?,
    val roles: Set<Role>,
)

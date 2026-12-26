package pl.piomin.services.myaward.shared.api

/**
 * Typed failure of an API call. Each case carries the stable, machine-readable `code` of the
 * Problem Details body at most, never the server's `detail` text: the UI maps `code` to a
 * localized message (kmp-conventions, Errors rule).
 */
sealed interface ApiError {
    /** 401: no valid access token. */
    data class Unauthorized(val code: String? = null) : ApiError

    /** 403: the token is valid but the caller may not use this operation. */
    data class Forbidden(val code: String? = null) : ApiError

    /** 404. */
    data class NotFound(val code: String? = null) : ApiError

    /** 409: the resource changed underneath the caller. */
    data class Conflict(val code: String? = null) : ApiError

    /** Any other non-success status (5xx, and 4xx without a dedicated case), with its status. */
    data class Server(val status: Int, val code: String? = null) : ApiError

    /** The server could not be reached or the connection failed or timed out. */
    data object Network : ApiError

    /** The response arrived but does not match the contract (wrong type, missing required field). */
    data object Malformed : ApiError
}

/** Result of a repository call: a domain value or a typed [ApiError]. */
sealed interface ApiResult<out T> {
    data class Success<out T>(val value: T) : ApiResult<T>

    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

/**
 * Thrown by the HTTP client's response validator for every non-2xx response. The message is
 * built from [error] only, so it can never carry server text.
 */
class ApiException(val error: ApiError) : RuntimeException(error.toString())

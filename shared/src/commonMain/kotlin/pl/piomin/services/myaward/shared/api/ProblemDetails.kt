package pl.piomin.services.myaward.shared.api

import kotlinx.serialization.Serializable

/**
 * RFC 9457 Problem Details body as sent by the backend. Every field is optional because an
 * error response is untrusted input: a gateway, a proxy or a crashing server may send anything.
 * Unknown keys are ignored. Only [code] is ever surfaced to callers (see [ApiError]); [detail]
 * is server text that must never reach the UI or a log.
 */
@Serializable
data class ProblemDetails(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val code: String? = null,
    val instance: String? = null,
)

package pl.piomin.services.myaward.shared.api

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Builds the one Ktor [HttpClient] both apps use. Defaults: JSON through kotlinx.serialization
 * (unknown keys ignored), timeouts, and a response validator that turns every non-2xx response
 * into an [ApiException] carrying a typed [ApiError]. No logging plugin is installed (tokens and
 * bodies must never be logged).
 */
object ApiClientFactory {
    const val CONNECT_TIMEOUT_MILLIS: Long = 10_000
    const val REQUEST_TIMEOUT_MILLIS: Long = 30_000

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * @param baseUrl server origin, supplied by configuration, never hard-coded.
     * @param engine test engine; null selects the platform engine (OkHttp or Darwin).
     * @param configure extra client configuration applied last; plan 01-09 installs bearer
     *   authentication here.
     */
    fun create(
        baseUrl: String,
        engine: HttpClientEngine? = null,
        configure: HttpClientConfig<*>.() -> Unit = {},
    ): HttpClient {
        val block: HttpClientConfig<*>.() -> Unit = {
            install(ContentNegotiation) { json(json) }
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
            defaultRequest { url(baseUrl) }
            HttpResponseValidator {
                validateResponse { response ->
                    if (!response.status.isSuccess()) {
                        throw ApiException(response.toApiError())
                    }
                }
            }
            configure()
        }
        return if (engine != null) HttpClient(engine, block) else HttpClient(block)
    }

    private suspend fun HttpResponse.toApiError(): ApiError {
        val code = readProblemCode()
        return when (status.value) {
            401 -> ApiError.Unauthorized(code)
            403 -> ApiError.Forbidden(code)
            404 -> ApiError.NotFound(code)
            409 -> ApiError.Conflict(code)
            else -> ApiError.Server(status.value, code)
        }
    }

    /** The stable code of a Problem Details body, or null when the body is absent or not Problem Details. */
    private suspend fun HttpResponse.readProblemCode(): String? {
        val text = bodyAsText()
        if (text.isBlank()) return null
        return try {
            json.decodeFromString<ProblemDetails>(text).code
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

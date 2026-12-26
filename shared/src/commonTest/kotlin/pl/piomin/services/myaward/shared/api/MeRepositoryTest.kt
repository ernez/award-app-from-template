package pl.piomin.services.myaward.shared.api

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import pl.piomin.services.myaward.api.generated.apis.MeApi
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.model.Me
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MeRepositoryTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val problem = headersOf(HttpHeaders.ContentType, "application/problem+json")

    private fun repository(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): ApiMeRepository {
        val client = ApiClientFactory.create(BASE_URL, MockEngine(handler))
        return ApiMeRepository(MeApi(BASE_URL, client))
    }

    private suspend fun resultFor(status: HttpStatusCode, body: String, headers: io.ktor.http.Headers): ApiResult<Me> =
        repository { respond(body, status, headers) }.me()

    @Test
    fun `200 with all fields maps to Me and calls GET api me`() = runTest {
        var seen: HttpRequestData? = null
        val repo = repository { request ->
            seen = request
            respond(
                """{"subject":"s-1","displayName":"Ana","email":"ana@example.test","roles":["shopper","company"]}""",
                HttpStatusCode.OK,
                json,
            )
        }

        val result = repo.me()

        assertEquals(
            ApiResult.Success(Me("s-1", "Ana", "ana@example.test", setOf(Role.SHOPPER, Role.COMPANY))),
            result,
        )
        assertEquals(HttpMethod.Get, seen?.method)
        assertEquals("/api/me", seen?.url?.encodedPath)
    }

    @Test
    fun `200 drops role names outside the four known roles`() = runTest {
        val result = resultFor(
            HttpStatusCode.OK,
            """{"subject":"s","displayName":"d","roles":["customer","superuser","offline_access"]}""",
            json,
        )

        assertEquals(setOf(Role.CUSTOMER), assertIs<ApiResult.Success<Me>>(result).value.roles)
    }

    @Test
    fun `200 without email gives a null email`() = runTest {
        val result = resultFor(HttpStatusCode.OK, """{"subject":"s","displayName":"d","roles":[]}""", json)

        assertNull(assertIs<ApiResult.Success<Me>>(result).value.email)
    }

    @Test
    fun `200 with explicit null email gives a null email`() = runTest {
        val result = resultFor(HttpStatusCode.OK, """{"subject":"s","displayName":"d","email":null,"roles":["admin"]}""", json)

        assertNull(assertIs<ApiResult.Success<Me>>(result).value.email)
    }

    @Test
    fun `200 body that omits the required subject is Malformed and gets no default`() = runTest {
        val result = resultFor(HttpStatusCode.OK, """{"displayName":"d","roles":[]}""", json)

        assertEquals(ApiResult.Failure(ApiError.Malformed), result)
    }

    @Test
    fun `200 body with a wrong field type is Malformed`() = runTest {
        val result = resultFor(HttpStatusCode.OK, """{"subject":"s","displayName":"d","roles":"admin"}""", json)

        assertEquals(ApiResult.Failure(ApiError.Malformed), result)
    }

    @Test
    fun `200 with a non JSON body is Malformed`() = runTest {
        val result = resultFor(HttpStatusCode.OK, "<html>hello</html>", headersOf(HttpHeaders.ContentType, "text/html"))

        assertEquals(ApiResult.Failure(ApiError.Malformed), result)
    }

    @Test
    fun `200 declared as JSON but not parseable is Malformed`() = runTest {
        val result = resultFor(HttpStatusCode.OK, "not json at all", json)

        assertEquals(ApiResult.Failure(ApiError.Malformed), result)
    }

    @Test
    fun `401 is Unauthorized`() = runTest {
        assertEquals(ApiResult.Failure(ApiError.Unauthorized()), resultFor(HttpStatusCode.Unauthorized, "", json))
    }

    @Test
    fun `403 is Forbidden`() = runTest {
        assertEquals(ApiResult.Failure(ApiError.Forbidden()), resultFor(HttpStatusCode.Forbidden, "", json))
    }

    @Test
    fun `404 is NotFound`() = runTest {
        assertEquals(ApiResult.Failure(ApiError.NotFound()), resultFor(HttpStatusCode.NotFound, "", json))
    }

    @Test
    fun `409 is Conflict and keeps the problem code`() = runTest {
        val result = resultFor(HttpStatusCode.Conflict, """{"title":"Conflict","status":409,"code":"in-use"}""", problem)

        assertEquals(ApiResult.Failure(ApiError.Conflict("in-use")), result)
    }

    @Test
    fun `500 problem details gives Server with the code and never the detail text`() = runTest {
        val secret = "stack trace at com.internal.Secret"
        val result = resultFor(
            HttpStatusCode.InternalServerError,
            """{"title":"Boom","status":500,"detail":"$secret","code":"internal"}""",
            problem,
        )

        assertEquals(ApiResult.Failure(ApiError.Server(500, "internal")), result)
        assertFalse(result.toString().contains(secret))
        assertFalse(ApiException((result as ApiResult.Failure).error).message.orEmpty().contains(secret))
    }

    @Test
    fun `500 with an HTML body gives Server without a code`() = runTest {
        val result = resultFor(
            HttpStatusCode.InternalServerError,
            "<html><body>Bad gateway</body></html>",
            headersOf(HttpHeaders.ContentType, "text/html"),
        )

        assertEquals(ApiResult.Failure(ApiError.Server(500, null)), result)
    }

    @Test
    fun `an unmapped client status gives Server with that status`() = runTest {
        val result = resultFor(HttpStatusCode.BadRequest, """{"title":"Bad","status":400,"code":"invalid"}""", problem)

        assertEquals(ApiResult.Failure(ApiError.Server(400, "invalid")), result)
    }

    @Test
    fun `a transport I O failure is Network`() = runTest {
        val repo = repository { throw IOException("connection reset") }

        assertEquals(ApiResult.Failure(ApiError.Network), repo.me())
    }

    @Test
    fun `cancelling the caller propagates cancellation instead of returning a result`() = runTest {
        val repo = repository { awaitCancellation() }
        var result: ApiResult<Me>? = null

        val job = launch { result = repo.me() }
        runCurrent()
        job.cancel()
        job.join()

        assertTrue(job.isCancelled)
        assertNull(result)
    }

    private companion object {
        const val BASE_URL = "http://api.test"
    }
}

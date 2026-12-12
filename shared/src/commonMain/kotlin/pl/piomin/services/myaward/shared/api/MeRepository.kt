package pl.piomin.services.myaward.shared.api

import io.ktor.client.call.NoTransformationFoundException
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import pl.piomin.services.myaward.api.generated.apis.MeApi
import pl.piomin.services.myaward.api.generated.models.MeResponse
import pl.piomin.services.myaward.shared.auth.Role
import pl.piomin.services.myaward.shared.model.Me

/** Source of the signed-in user's profile; an interface so session logic is tested against a fake. */
interface MeRepository {
    suspend fun me(): ApiResult<Me>
}

/**
 * Reads the signed-in user from `GET /api/me` through the client generated from the contract
 * and turns every outcome into an [ApiResult]; nothing but cancellation is thrown.
 */
class ApiMeRepository(private val api: MeApi) : MeRepository {
    override suspend fun me(): ApiResult<Me> =
        try {
            ApiResult.Success(api.getMe().body().toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            ApiResult.Failure(e.error)
        } catch (_: RefreshUnavailableException) {
            // The session was not rejected, only the refresh could not reach the identity provider.
            ApiResult.Failure(ApiError.Network)
        } catch (_: SerializationException) {
            ApiResult.Failure(ApiError.Malformed)
        } catch (_: ContentConvertException) {
            ApiResult.Failure(ApiError.Malformed)
        } catch (_: NoTransformationFoundException) {
            ApiResult.Failure(ApiError.Malformed)
        } catch (_: Exception) {
            // Whatever else the transport raised (I/O error, timeout, platform-specific engine
            // failure such as the Darwin engine's NSError wrapper) means the call did not complete.
            ApiResult.Failure(ApiError.Network)
        }

    private fun MeResponse.toDomain() =
        Me(subject = subject, displayName = displayName, email = email, roles = roles.mapNotNull(Role::fromClaim).toSet())
}

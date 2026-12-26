package pl.piomin.services.myaward.shared.fakes

import pl.piomin.services.myaward.shared.api.ApiResult
import pl.piomin.services.myaward.shared.api.MeRepository
import pl.piomin.services.myaward.shared.model.Me

/** Scripted [MeRepository]: returns the given result on every call and counts the calls. */
class FakeMeRepository(private val result: ApiResult<Me>) : MeRepository {
    var calls: Int = 0
        private set

    override suspend fun me(): ApiResult<Me> {
        calls++
        return result
    }
}

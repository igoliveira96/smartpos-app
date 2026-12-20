package com.igorgoulart.smartpos.data

import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import com.igorgoulart.smartpos.data.remote.ApiException
import com.igorgoulart.smartpos.data.remote.apiCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(val id: String, val name: String, val email: String, val active: Boolean)

@Serializable
data class StoreUnit(val id: String, val name: String, val code: String, val active: Boolean)

@Serializable
data class UserUnits(val userId: String, val units: List<StoreUnit>)

data class HomeData(val profile: UserProfile, val units: List<StoreUnit>)

fun interface HomeDataSource {
    suspend fun load(): HomeData
}

class HomeRepository @Inject constructor(private val api: HomeApi) : HomeDataSource {
    override suspend fun load(): HomeData = withContext(Dispatchers.IO) {
        coroutineScope {
            val profileRequest = async { apiCall { api.profile() } }
            val unitsRequest = async { apiCall { api.units() } }
            val profile = profileRequest.await()
            val assigned = unitsRequest.await()
            if (profile.id != assigned.userId) throw IOException("As unidades não correspondem ao usuário.")
            if (!profile.active) throw ApiException(403)
            HomeData(
                profile,
                assigned.units.filter { it.active }.distinctBy { it.id }
                    .sortedWith(compareBy<StoreUnit> { it.name.lowercase(Locale.ROOT) }.thenBy { it.code })
            )
        }
    }

}

package ca.cstjean.pokeledger.data.catalog.remote

import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

@Serializable
data class CoreV1Criteria(val setId: String, val name: String, val number: String)

@Serializable
data class CoreV1Verification(val type: String, val criteria: CoreV1Criteria)

@Serializable
data class CoreV1Verdict(val status: String, val id: String? = null)

@Serializable
data class CoreV1LocalItem(
    val name: String,
    val number: String,
    val setId: String,
    val finish: String,
    val quantity: Int
)

interface CoreV1LocalRoutes {
    @POST("catalog/verify")
    suspend fun verify(@Body body: CoreV1Verification): Response<CoreV1Verdict>

    @POST("collection/items/local")
    suspend fun add(@Body body: CoreV1LocalItem): Response<PossessionDto>
}

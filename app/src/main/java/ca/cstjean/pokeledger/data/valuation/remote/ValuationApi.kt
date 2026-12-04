package ca.cstjean.pokeledger.data.valuation.remote

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Headers

/** Proposed Core endpoint, not delivered in main/v0.1.0. See docs/api/valuation-contract.md. */
interface ValuationApi {
    @Headers("Cache-Control: no-cache")
    @GET("collection/valuation")
    suspend fun estimate(): Response<CollectionValuationDto>
}

@Serializable
data class CollectionValuationDto(
    val currency: String,
    val estimatedAt: String,
    val total: String?,
    val items: List<ValuedPossessionDto>
)

@Serializable
data class ValuedPossessionDto(
    val id: String,
    val cardId: String,
    val name: String,
    val setName: String? = null,
    val number: String? = null,
    val finish: String,
    val quantity: Int,
    val price: ReferencePriceDto? = null,
    val missingReason: String? = null
)

@Serializable
data class ReferencePriceDto(
    val amount: String,
    val source: String,
    val referencedAt: String,
    val referencedAtIsReadDate: Boolean = false
)

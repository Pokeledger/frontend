package ca.cstjean.pokeledger.data.catalog.remote

import ca.cstjean.pokeledger.data.inventory.remote.LocalItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface CoreV1LocalRoutes {
    @POST("catalog/verify")
    suspend fun verify(@Body body: CardVerificationDto): Response<VerificationVerdictDto>

    @POST("collection/items/local")
    suspend fun add(@Body body: LocalItemRequestDto): Response<PossessionDto>
}

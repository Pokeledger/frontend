package ca.cstjean.pokeledger.data.trades.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Friends and trades on Core (N3.3–N3.9 of the plan, docs/api/trades-contract.md). None of these routes is on Core
 * main: MockTradesApi answers while `pokeledger.mock.trades` is on. The annotations do not prove a route exists.
 * N3.10 (`/complete`) has no validated route and is deliberately absent.
 */
@Suppress("TooManyFunctions") // One function per route of the contract.
interface TradesApi {
    @POST("friend-requests")
    suspend fun sendFriendRequest(@Body body: FriendRequestBodyDto): Response<FriendRequestDto>

    @GET("friend-requests")
    suspend fun friendRequests(
        @Query("direction") direction: String,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<FriendRequestPageDto>

    @POST("friend-requests/{id}/accept")
    suspend fun acceptFriendRequest(@Path("id") id: String): Response<FriendRequestDto>

    @POST("friend-requests/{id}/reject")
    suspend fun rejectFriendRequest(@Path("id") id: String): Response<FriendRequestDto>

    @GET("friends")
    suspend fun friends(
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<ProfilePageDto>

    @DELETE("friends/{profileId}")
    suspend fun removeFriend(@Path("profileId") profileId: String): Response<DeletedDto>

    @POST("trade-offers")
    suspend fun createOffer(@Body body: CreateOfferDto): Response<OfferDto>

    @PATCH("trade-offers/{offerId}")
    suspend fun changeOffer(
        @Path("offerId") offerId: String,
        @Body body: ChangeOfferDto
    ): Response<OfferDto>

    @DELETE("trade-offers/{offerId}")
    suspend fun withdrawOffer(
        @Path("offerId") offerId: String,
        @Query("expectedRevision") expectedRevision: Int
    ): Response<DeletedDto>

    @Suppress("LongParameterList") // One parameter per filter of the route.
    @GET("trade-offers")
    suspend fun offers(
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int,
        @Query("cardId") cardId: String? = null,
        @Query("setId") setId: String? = null,
        @Query("name") name: String? = null,
        @Query("rarity") rarity: String? = null,
        @Query("finish") finish: String? = null,
        @Query("nationalPokedexNumber") nationalPokedexNumber: Int? = null,
        @Query("ownerId") ownerId: String? = null,
        @Query("matchesMyWishlist") matchesMyWishlist: Boolean? = null
    ): Response<OfferPageDto>

    @GET("trade-offers/{offerId}")
    suspend fun offer(@Path("offerId") offerId: String): Response<OfferDto>

    @POST("trade-proposals")
    suspend fun createProposal(@Body body: CreateProposalDto): Response<ProposalDto>

    @GET("trade-proposals")
    suspend fun proposals(
        @Query("direction") direction: String,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int,
        @Query("status") status: String? = null
    ): Response<ProposalPageDto>

    @GET("trade-proposals/{proposalId}")
    suspend fun proposal(@Path("proposalId") proposalId: String): Response<ProposalDto>

    @POST("trade-proposals/{proposalId}/{action}")
    suspend fun transition(
        @Path("proposalId") proposalId: String,
        @Path("action") action: String,
        @Body body: ExpectedRevisionDto
    ): Response<ProposalDto>

    @GET("trade-proposals/{proposalId}/contact")
    suspend fun contact(@Path("proposalId") proposalId: String): Response<ContactDto>
}

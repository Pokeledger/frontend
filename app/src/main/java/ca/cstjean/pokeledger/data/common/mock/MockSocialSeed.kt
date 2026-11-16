package ca.cstjean.pokeledger.data.common.mock

import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import java.time.Instant

/**
 * Demo traders of the simulated server (N3), each a real simulated account (password `Pikachu25`) so both sides
 * of a trade can be tried on two phones:
 * - Ondine (`ondine@pokeledger.test`): public profile with a contact message; offers Umbreon holo, which Ash's goal
 *   « Famille Évoli » misses (filter « Ma wishlist »).
 * - Pierre (`pierre@pokeledger.test`): private profile, friend of Ash, so Ash sees their offer.
 * - Régis (`regis@pokeledger.test`): public profile, has sent Ash a friend request.
 * Ash's profile starts private, without a contact message (N3.1 default).
 */
@Suppress("MagicNumber") // Seed data: the quantities are the data.
internal object MockSocialSeed {
    const val ONDINE_ID = "8d7e6f5a-0000-4000-8000-000000000021"
    const val PIERRE_ID = "8d7e6f5a-0000-4000-8000-000000000022"
    const val REGIS_ID = "8d7e6f5a-0000-4000-8000-000000000023"
    const val ONDINE_EMAIL = "ondine@pokeledger.test"
    const val PIERRE_EMAIL = "pierre@pokeledger.test"
    const val REGIS_EMAIL = "regis@pokeledger.test"

    private val start = Instant.parse("2026-11-10T15:00:00Z").toEpochMilli()

    /**
     * Adds these traders to a state that has none yet, also a state saved by an older version of the app, so the
     * Échanges tab has content. Never replaces existing social data.
     */
    fun addTo(state: MockState) {
        val seeded = state.social.profiles.isNotEmpty() || state.accounts.any { it.id == ONDINE_ID }
        if (!seeded) {
            state.accounts += accounts()
            users().forEach { (id, data) -> state.users.putIfAbsent(id, data) }
            val seed = socialState()
            state.social.profiles += seed.profiles
            state.social.friendRequests += seed.friendRequests
            state.social.offers += seed.offers
        }
    }

    fun addSharedBinders(state: MockState) {
        if (state.social.sharedBindersSeeded) return
        listOf(ONDINE_ID, PIERRE_ID, REGIS_ID).forEach { id ->
            state.users[id]?.let { data ->
                if (data.binders.isEmpty() && data.possessions.isNotEmpty()) {
                    data.binders += StoredBinder(
                        "social-$id",
                        "Favoris",
                        data.possessions.map {
                            StoredBinderEntry("shared-${it.id}", it.id)
                        }
                    )
                }
            }
        }
        state.social.sharedBindersSeeded = true
    }

    fun accounts(): List<MockAccount> = listOf(
        MockSeed.account(
            ONDINE_ID,
            ONDINE_EMAIL,
            "Ondine",
            MockAuthScenarios.USER_PASSWORD,
            "user"
        ),
        MockSeed.account(
            PIERRE_ID,
            PIERRE_EMAIL,
            "Pierre",
            MockAuthScenarios.USER_PASSWORD,
            "user"
        ),
        MockSeed.account(
            REGIS_ID,
            REGIS_EMAIL,
            "Regis_Chen",
            MockAuthScenarios.USER_PASSWORD,
            "user"
        )
    )

    /** Their stock, so an offer is backed by a real possession of the mock. */
    fun users(): Map<String, MockUserData> = mapOf(
        ONDINE_ID to stock("ondine", "sv8pt5-60" to "holo" to 2, "sv3pt5-7" to "normal" to 3),
        PIERRE_ID to stock("pierre", "sv8pt5-40" to "normal" to 2),
        REGIS_ID to stock("regis", "sv3pt5-151" to "holo" to 1, "sv3pt5-4" to "normal" to 4)
    )

    fun socialState(): MockSocialState = MockSocialState(
        profiles = mutableListOf(
            StoredProfile(MockSeed.ASH_ID, MockAuthScenarios.USER_USERNAME),
            StoredProfile(
                ONDINE_ID,
                "Ondine",
                visibility = "public",
                contactMessage = "Discord : ondine_azuria — échanges en main propre à Azuria."
            ),
            StoredProfile(PIERRE_ID, "Pierre", contactMessage = "Courriel : pierre@argenta.test"),
            StoredProfile(REGIS_ID, "Regis_Chen", visibility = "public")
        ),
        friendRequests = mutableListOf(
            StoredFriendRequest("seed-friend-1", PIERRE_ID, MockSeed.ASH_ID, "accepted", start),
            StoredFriendRequest("seed-friend-2", REGIS_ID, MockSeed.ASH_ID, "pending", start + HOUR)
        ),
        offers = mutableListOf(
            offer("seed-offer-1", ONDINE_ID, "ondine-1", "sv8pt5-60", "holo", 1, 2),
            offer("seed-offer-2", ONDINE_ID, "ondine-2", "sv3pt5-7", "normal", 2, 3),
            offer("seed-offer-3", PIERRE_ID, "pierre-1", "sv8pt5-40", "normal", 1, 4),
            offer("seed-offer-4", REGIS_ID, "regis-1", "sv3pt5-151", "holo", 1, 5)
        )
    )

    private fun stock(prefix: String, vararg items: Pair<Pair<String, String>, Int>) = MockUserData(
        possessions = items.mapIndexed { index, (cardAndFinish, quantity) ->
            StoredPossession(
                "$prefix-${index + 1}",
                cardAndFinish.first,
                cardAndFinish.second,
                quantity
            )
        }.toMutableList()
    )

    @Suppress("LongParameterList") // One argument per field of the offer.
    private fun offer(
        id: String,
        owner: String,
        possession: String,
        cardId: String,
        finish: String,
        quantity: Int,
        hours: Int
    ) = StoredOffer(
        id = id,
        ownerId = owner,
        possessionId = possession,
        card = checkNotNull(MockCatalogData.find(cardId)) { "Unknown seed card $cardId" },
        finish = finish,
        quantity = quantity,
        createdAtMillis = start + hours * HOUR
    )

    private const val HOUR = 60L * 60 * 1000
}

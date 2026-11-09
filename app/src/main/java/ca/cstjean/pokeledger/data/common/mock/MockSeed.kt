package ca.cstjean.pokeledger.data.common.mock

import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto

/**
 * First state of the simulated server: the ready-made accounts of [MockAuthScenarios], and for Ash an
 * inventory and two goals close to the Évoli mock-up (« Famille Évoli » at 6 cards out of 9, « Extension
 * 151 »). Fixed identifiers, so that the data stays attached to its account across launches.
 */
@Suppress("MagicNumber") // Seed data: the quantities are the data.
object MockSeed {
    const val ASH_ID = "8d7e6f5a-0000-4000-8000-000000000001"
    const val ADMIN_ID = "8d7e6f5a-0000-4000-8000-000000000002"
    const val EXPIRING_ID = "8d7e6f5a-0000-4000-8000-000000000003"

    fun initialState(): MockState = MockState(
        accounts = mutableListOf(
            account(
                ASH_ID,
                MockAuthScenarios.USER_EMAIL,
                MockAuthScenarios.USER_USERNAME,
                MockAuthScenarios.USER_PASSWORD,
                "user"
            ),
            account(
                ADMIN_ID,
                MockAuthScenarios.ADMIN_EMAIL,
                MockAuthScenarios.ADMIN_USERNAME,
                MockAuthScenarios.ADMIN_PASSWORD,
                "admin"
            ),
            account(
                EXPIRING_ID,
                MockAuthScenarios.EXPIRING_EMAIL,
                "Expire",
                MockAuthScenarios.USER_PASSWORD,
                "user"
            )
        ),
        users = mutableMapOf(ASH_ID to ashData())
    )

    fun account(id: String, email: String, username: String, password: String, role: String) =
        MockAccount(id, email, username, MockServer.hash(id, password), role)

    private fun ashData() = MockUserData(
        possessions = listOf(
            "sv3pt5-1" to "normal" to 1,
            "sv3pt5-25" to "normal" to 3,
            "sv3pt5-133" to "holo" to 1,
            "sv3pt5-133" to "normal" to 1,
            "sv3pt5-134" to "normal" to 1,
            "sv3pt5-135" to "normal" to 2,
            "sv3pt5-136" to "reverse" to 1,
            "sv8pt5-11" to "normal" to 1,
            "sv8pt5-34" to "holo" to 1,
            "sv1-189" to "normal" to 2,
            "sve-3" to "normal" to 4
        ).mapIndexed { index, (cardAndFinish, quantity) ->
            StoredPossession(
                id = "seed-possession-${index + 1}",
                cardId = cardAndFinish.first,
                finish = cardAndFinish.second,
                quantity = quantity
            )
        }.toMutableList(),
        binders = ashBinders(),
        goals = mutableListOf(
            StoredGoal(
                id = "seed-goal-eevee",
                name = "Famille Évoli",
                kind = "custom",
                setId = null,
                targets = listOf(
                    target("sv3pt5-133", 1, "medium"),
                    target("sv3pt5-134", 1, "medium"),
                    target("sv3pt5-135", 1, "medium"),
                    target("sv3pt5-136", 1, "medium"),
                    target("sv8pt5-34", 1, "medium"),
                    target("sv8pt5-60", 1, "high"),
                    target("sv8pt5-11", 1, "medium"),
                    target("svp-174", 2, "low"),
                    target("sv8pt5-40", 1, "high")
                )
            ),
            StoredGoal(
                id = "seed-goal-151",
                name = "Extension 151",
                kind = "set",
                setId = MockCatalogData.SET_151,
                targets = MockCatalogData.cards
                    .filter { it.setId == MockCatalogData.SET_151 }
                    .filterNot { with(MockCatalogData) { it.isSecret() } }
                    .map { target(it.id, 1, "medium") }
            )
        )
    )

    // The Eevee family in a personal order that is not the order of the numbers, and an empty binder.
    private fun ashBinders() = mutableListOf(
        StoredBinder(
            id = "seed-binder-eevee",
            name = "Famille Évoli",
            entries = listOf(7, 5, 6, 3, 9, 8).map {
                StoredBinderEntry("seed-entry-$it", "seed-possession-$it")
            }
        ),
        StoredBinder(id = "seed-binder-trade", name = "À échanger")
    )

    private fun target(cardId: String, quantity: Int, priority: String) =
        TargetRequestDto(cardId, quantity, priority)
}

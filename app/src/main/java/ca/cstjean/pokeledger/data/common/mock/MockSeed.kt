package ca.cstjean.pokeledger.data.common.mock

import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.history.mock.MockHistoryScenarios
import ca.cstjean.pokeledger.data.history.remote.ImportSummaryDto
import ca.cstjean.pokeledger.data.profile.mock.MockProfileScenarios
import java.time.Instant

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
        accounts = demoAccounts(),
        users = mutableMapOf(
            ASH_ID to ashData(),
            MockHistoryScenarios.OFFLINE_ID to failingHistory(MockHistoryScenarios.OFFLINE),
            MockHistoryScenarios.SERVER_ERROR_ID to
                failingHistory(MockHistoryScenarios.SERVER_ERROR),
            MockHistoryScenarios.TOO_MANY_REQUESTS_ID to
                failingHistory(MockHistoryScenarios.TOO_MANY_REQUESTS)
        )
    )

    private fun demoAccounts() = listOf(
        account(
            ASH_ID,
            MockAuthScenarios.USER_EMAIL,
            MockAuthScenarios.USER_USERNAME,
            MockAuthScenarios.USER_PASSWORD,
            "user"
        ).copy(displayName = "Ash Ketchum", bio = "Trainer from Pallet Town."),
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
        ),
        failingAccount(
            MockHistoryScenarios.OFFLINE_ID,
            MockHistoryScenarios.OFFLINE_EMAIL,
            "Historique_Hors_Ligne"
        ),
        failingAccount(
            MockHistoryScenarios.SERVER_ERROR_ID,
            MockHistoryScenarios.SERVER_ERROR_EMAIL,
            "Historique_Erreur"
        ),
        failingAccount(
            MockHistoryScenarios.TOO_MANY_REQUESTS_ID,
            MockHistoryScenarios.TOO_MANY_REQUESTS_EMAIL,
            "Historique_Trop"
        ),
        failingAccount(
            MockProfileScenarios.OFFLINE_ID,
            MockProfileScenarios.OFFLINE_EMAIL,
            "Profil_Hors_Ligne"
        ),
        failingAccount(
            MockProfileScenarios.SERVER_ERROR_ID,
            MockProfileScenarios.SERVER_ERROR_EMAIL,
            "Profil_Erreur"
        ),
        failingAccount(
            MockProfileScenarios.REFUSED_ID,
            MockProfileScenarios.REFUSED_EMAIL,
            "Profil_Refuse"
        )
    ).toMutableList()

    private fun failingHistory(scenario: String) = MockUserData(historyScenario = scenario)

    private fun failingAccount(id: String, email: String, username: String) =
        account(id, email, username, MockAuthScenarios.USER_PASSWORD, "user")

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
        history = ashHistory(),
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

    /** Stable examples for the explicitly simulated history of a real account. */
    fun demoHistory(): MutableList<StoredHistoryEvent> = ashHistory()

    // One import and 25 movements: more than a page; shared instants exercise stable ordering.
    private fun ashHistory(): MutableList<StoredHistoryEvent> {
        val start = Instant.parse("2026-11-01T14:00:00Z").toEpochMilli()
        val movements = listOf(
            Triple("acquisition", "sv3pt5-25", "normal" to 3),
            Triple("acquisition", "sv3pt5-133", "holo" to 1),
            Triple("acquisition", "sv3pt5-133", "normal" to 1),
            Triple("correction", "sv3pt5-135", "normal" to 1),
            Triple("acquisition", "sv3pt5-136", "reverse" to 1),
            Triple("removal", "sv8pt5-11", "holo" to -1),
            Triple("acquisition", "sv8pt5-34", "holo" to 1),
            Triple("acquisition", "sv1-189", "normal" to 2),
            Triple("correction", "sve-3", "normal" to -1),
            Triple("acquisition", "sve-3", "normal" to 4)
        )
        val events = mutableListOf(
            StoredHistoryEvent(
                id = 1,
                type = "import",
                occurredAtMillis = start,
                summary = ImportSummaryDto(
                    copiesAdded = 214,
                    cardsCreated = 160,
                    cardsUpdated = 40,
                    unrecognized = 3
                )
            )
        )
        repeat(25) { index ->
            val (type, cardId, finishAndDelta) = movements[index % movements.size]
            events += StoredHistoryEvent(
                id = index + 2,
                type = type,
                // Every ten hours or so; events 10 and 11 happen at the same instant.
                occurredAtMillis = start + (
                    if (index ==
                        9
                    ) {
                        index
                    } else {
                        index + 1
                    }
                    ) * TEN_HOURS_MILLIS,
                cardId = cardId,
                finish = finishAndDelta.first,
                quantityDelta = finishAndDelta.second
            )
        }
        return events
    }

    private const val TEN_HOURS_MILLIS = 10L * 60 * 60 * 1000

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

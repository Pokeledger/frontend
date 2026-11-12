package ca.cstjean.pokeledger.data.history.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData

/**
 * Ready-made accounts that make the simulated history fail, all with the password of the demo account
 * ([ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios.USER_PASSWORD]). The success case is Ash, whose
 * history spans two pages with one single « Import » line; the empty case is the admin account.
 */
object MockHistoryScenarios {
    const val OFFLINE_EMAIL = "history-offline@pokeledger.test"
    const val SERVER_ERROR_EMAIL = "history-servererror@pokeledger.test"
    const val TOO_MANY_REQUESTS_EMAIL = "history-toomany@pokeledger.test"

    const val OFFLINE_ID = "8d7e6f5a-0000-4000-8000-000000000011"
    const val SERVER_ERROR_ID = "8d7e6f5a-0000-4000-8000-000000000012"
    const val TOO_MANY_REQUESTS_ID = "8d7e6f5a-0000-4000-8000-000000000013"

    /** The scenario each account stores, in the words of the other simulated services. */
    val OFFLINE = MockCatalogData.OFFLINE
    val SERVER_ERROR = MockCatalogData.SERVER_ERROR
    val TOO_MANY_REQUESTS = MockCatalogData.TOO_MANY_REQUESTS
}

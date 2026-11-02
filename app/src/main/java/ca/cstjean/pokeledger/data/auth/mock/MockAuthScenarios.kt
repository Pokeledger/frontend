package ca.cstjean.pokeledger.data.auth.mock

/** Values that trigger each simulated response (case-insensitive). Any other valid input succeeds. */
object MockAuthScenarios {
    const val TAKEN_EMAIL = "taken@pokeledger.test"
    const val TAKEN_USERNAME = "taken"
    const val NETWORK_ERROR_EMAIL = "offline@pokeledger.test"
    const val SERVER_ERROR_EMAIL = "servererror@pokeledger.test"
    const val EMPTY_RESPONSE_EMAIL = "empty@pokeledger.test"
    const val TOO_MANY_REQUESTS_EMAIL = "toomany@pokeledger.test"
}

package ca.cstjean.pokeledger.data.auth.mock

/**
 * Values that trigger each simulated response (case-insensitive, except passwords). Any other valid
 * sign-up succeeds; any other sign-in is refused unless it matches an account created by sign-up
 * (kept on the device by the simulated server).
 */
object MockAuthScenarios {
    const val TAKEN_EMAIL = "taken@pokeledger.test"
    const val TAKEN_USERNAME = "taken"
    const val NETWORK_ERROR_EMAIL = "offline@pokeledger.test"
    const val SERVER_ERROR_EMAIL = "servererror@pokeledger.test"
    const val EMPTY_RESPONSE_EMAIL = "empty@pokeledger.test"
    const val TOO_MANY_REQUESTS_EMAIL = "toomany@pokeledger.test"

    /** Ready-made accounts: sign in with the email or the username. */
    const val USER_EMAIL = "ash@pokeledger.test"
    const val USER_USERNAME = "Ash_Ketchum"
    const val USER_PASSWORD = "Pikachu25"
    const val ADMIN_EMAIL = "admin@pokeledger.test"
    const val ADMIN_USERNAME = "Professeur_Chen"
    const val ADMIN_PASSWORD = "Bulbizarre1"

    /** Signs in with [USER_PASSWORD], then the server refuses the session at the next renewal. */
    const val EXPIRING_EMAIL = "expired@pokeledger.test"
}

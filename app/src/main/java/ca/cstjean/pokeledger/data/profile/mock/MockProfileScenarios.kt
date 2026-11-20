package ca.cstjean.pokeledger.data.profile.mock

/** Accounts whose simulated profile fails (password `Pikachu25`). */
object MockProfileScenarios {
    /** Every read and save fails like a lost network. */
    const val OFFLINE_ID = "8d7e6f5a-0000-4000-8000-000000000014"
    const val OFFLINE_EMAIL = "profileoffline@pokeledger.test"

    /** Every read and save answers 500. */
    const val SERVER_ERROR_ID = "8d7e6f5a-0000-4000-8000-000000000015"
    const val SERVER_ERROR_EMAIL = "profileservererror@pokeledger.test"

    /** Reads work; every save is refused with `400 VALIDATION_FAILED`. */
    const val REFUSED_ID = "8d7e6f5a-0000-4000-8000-000000000016"
    const val REFUSED_EMAIL = "profilerefused@pokeledger.test"

    val IDS = setOf(OFFLINE_ID, SERVER_ERROR_ID, REFUSED_ID)
}

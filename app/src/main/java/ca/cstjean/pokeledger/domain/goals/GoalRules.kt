package ca.cstjean.pokeledger.domain.goals

enum class NameError { REQUIRED, TOO_LONG }

/** Validation of a goal before it is sent. The server applies the same rules (goals-contract.md). */
object GoalRules {
    const val NAME_MAX = 100

    fun nameError(name: String): NameError? = when {
        name.isBlank() -> NameError.REQUIRED
        name.trim().length > NAME_MAX -> NameError.TOO_LONG
        else -> null
    }

    /**
     * RM-GOL-08 (proposed rule): a card appears once in a goal. A second one is refused, never merged,
     * so nothing is counted twice.
     */
    fun isDuplicate(cardIdsInGoal: Collection<String>, cardId: String): Boolean =
        cardId in cardIdsInGoal
}

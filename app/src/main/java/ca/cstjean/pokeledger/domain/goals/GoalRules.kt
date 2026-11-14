package ca.cstjean.pokeledger.domain.goals

enum class NameError { REQUIRED, TOO_LONG }

/** Validation of a goal before it is sent. The server applies the same rules (docs/api/goals-contract.md). */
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

    /**
     * Progress of a goal (see [GoalProgress]). In a set goal, secret cards are left out of the count
     * (RM-GOL-09); any other goal counts every wanted card, secret ones included, since the user chose them.
     */
    fun progress(kind: GoalKind, targets: List<GoalTarget>): GoalProgress {
        val counted = if (kind == GoalKind.SET) targets.filterNot { it.isSecret } else targets
        return progressOf(counted)
    }

    /**
     * The secret cards of a set goal, apart from its base set (RM-GOL-09, Q8): they never enter the
     * percentage of the set. Null for another kind of goal (it counts them itself) or without secret cards.
     */
    fun secretProgress(kind: GoalKind, targets: List<GoalTarget>): GoalProgress? =
        targets.filter { it.isSecret }.takeIf { kind == GoalKind.SET && it.isNotEmpty() }
            ?.let(::progressOf)

    // Cards reached, and the copies of RM-GOL-06: acquired = min(owned, target), missing = max(target - owned, 0).
    private fun progressOf(counted: List<GoalTarget>) = GoalProgress(
        completed = counted.count { it.isComplete },
        total = counted.size,
        acquired = counted.sumOf { it.acquired },
        target = counted.sumOf { it.targetQuantity },
        missing = counted.sumOf { it.missing }
    )

    /**
     * The cards still missing across [goals], each once: its largest shortfall and its highest priority
     * (a card wanted by two goals is not missing twice: copies owned are never reserved, RM-GOL-05).
     * Sorted by priority, then by name.
     */
    fun missingCards(goals: List<Goal>): List<MissingCard> = goals
        .flatMap { goal -> goal.targets.filter { it.missing > 0 } }
        .groupBy { it.card.id }
        .values
        .map { same ->
            MissingCard(
                card = same.first().card,
                missing = same.maxOf { it.missing },
                priority = same.minOf { it.priority },
                goalCount = same.size
            )
        }
        .sortedWith(compareBy({ it.priority }, { it.card.name.lowercase() }))
}

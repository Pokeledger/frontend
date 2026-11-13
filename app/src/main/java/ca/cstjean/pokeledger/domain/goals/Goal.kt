package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import kotlin.math.roundToInt

/** Priority of a wanted card (RM-GOL-03). Unrelated to the priority of Jira tickets. */
enum class Priority(val apiValue: String) {
    HIGH("high"),
    MEDIUM("medium"),
    LOW("low");

    companion object {
        fun fromApi(value: String): Priority? = entries.firstOrNull { it.apiValue == value }
    }
}

/** A wishlist and a goal share one structure (RM-GOL-01): only the way they are filled differs. */
enum class GoalKind(val apiValue: String) {
    WISHLIST("wishlist"),
    SET("set"),
    CUSTOM("custom");

    companion object {
        fun fromApi(value: String): GoalKind? = entries.firstOrNull { it.apiValue == value }
    }
}

/**
 * A wanted card: [targetQuantity] copies of [card] at [priority]. [owned] is the total held in every
 * finish, read by the server each time; it is never reserved for this goal (RM-GOL-05).
 * A card that is not owned is still wanted: this creates no possession (RM-GOL-04).
 */
data class GoalTarget(
    val card: CatalogCard,
    val targetQuantity: Int,
    val priority: Priority,
    val owned: Int = 0,
    val isSecret: Boolean = false
) {
    /** RM-GOL-06: copies counted towards the target, never more than the target. */
    val acquired: Int get() = minOf(owned, targetQuantity)

    /** RM-GOL-06: copies still to find. */
    val missing: Int get() = maxOf(targetQuantity - owned, 0)

    val isOwned: Boolean get() = owned > 0

    val isComplete: Boolean get() = missing == 0
}

/**
 * How far a goal is: [completed] cards reached their target, out of [total] counted cards.
 * Rule chosen with the product owner while RM-GOL-11 is open with the client: a card counts once the
 * copies owned, all finishes together, reach its target quantity.
 *
 * The copies, as the service gives them (RM-GOL-06): [acquired] (never more than the target of a card),
 * [target] and [missing]. All zero when the service gave none: nothing is invented.
 */
data class GoalProgress(
    val completed: Int,
    val total: Int,
    val acquired: Int = 0,
    val target: Int = 0,
    val missing: Int = (target - acquired).coerceAtLeast(0)
) {
    /** Every counted card reached its target; never true for an empty goal (RM-GOL-07). */
    val isComplete: Boolean get() = total > 0 && completed >= total

    /** The copies are known: the service gave a target. */
    val hasCopies: Boolean get() = target > 0

    /**
     * Rounded percentage, never 100 before every card is reached; null for an empty goal (RM-GOL-07),
     * which has nothing to complete.
     */
    val percent: Int?
        get() = when {
            total <= 0 -> null
            completed >= total -> FULL
            else -> ((completed * FULL.toDouble()) / total).roundToInt().coerceAtMost(FULL - 1)
        }

    private companion object {
        const val FULL = 100
    }
}

/** A goal with its wanted cards. Secret cards are kept apart from the base set (RM-GOL-09). */
data class Goal(
    val id: String,
    val name: String,
    val kind: GoalKind,
    val setId: String?,
    val setName: String?,
    val targets: List<GoalTarget>,
    /** The progress computed by the server (A1); preferred to the local calculation, kept as a fallback. */
    val serverProgress: GoalProgress? = null,
    val serverSecretProgress: GoalProgress? = null
) {
    val baseTargets: List<GoalTarget> get() = targets.filterNot { it.isSecret }

    val secretTargets: List<GoalTarget> get() = targets.filter { it.isSecret }

    val progress: GoalProgress get() = serverProgress ?: GoalRules.progress(kind, targets)

    /** The secret cards of a set goal, counted apart from its base set (RM-GOL-09); null when there is none. */
    val secretProgress: GoalProgress? get() = serverSecretProgress
        ?: GoalRules.secretProgress(kind, targets)
}

/** A goal as listed, with its progress; the wanted cards are read when it is opened. */
data class GoalSummary(
    val id: String,
    val name: String,
    val kind: GoalKind,
    val setName: String?,
    val targetCount: Int,
    val progress: GoalProgress = GoalProgress(0, targetCount),
    /** The secret cards of a set goal, apart from [progress]; null when the goal has none. */
    val secretProgress: GoalProgress? = null
)

/** A card still missing from the goals: the largest shortfall, the highest priority (RM-GOL-05). */
data class MissingCard(
    val card: CatalogCard,
    val missing: Int,
    val priority: Priority,
    val goalCount: Int = 1
)

/** An extension a set goal can follow. */
data class SetOption(val id: String, val name: String)

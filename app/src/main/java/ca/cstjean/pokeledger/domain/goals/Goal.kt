package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.catalog.CatalogCard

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

/** A goal with its wanted cards. Secret cards are kept apart from the base set (RM-GOL-09). */
data class Goal(
    val id: String,
    val name: String,
    val kind: GoalKind,
    val setId: String?,
    val setName: String?,
    val targets: List<GoalTarget>
) {
    val baseTargets: List<GoalTarget> get() = targets.filterNot { it.isSecret }

    val secretTargets: List<GoalTarget> get() = targets.filter { it.isSecret }
}

/** A goal as listed: the wanted cards are read when it is opened. */
data class GoalSummary(
    val id: String,
    val name: String,
    val kind: GoalKind,
    val setName: String?,
    val targetCount: Int
)

/** An extension a set goal can follow. */
data class SetOption(val id: String, val name: String)

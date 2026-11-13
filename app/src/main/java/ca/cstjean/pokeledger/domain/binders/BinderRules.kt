package ca.cstjean.pokeledger.domain.binders

import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CatalogCard

/** Why a binder name is refused (RM-BND-01). */
enum class BinderNameError { REQUIRED, TOO_LONG }

/** What the app checks before sending a name; the server applies the same rule and has the last word. */
object BinderRules {
    const val NAME_MAX = 100

    fun nameError(name: String): BinderNameError? = when {
        name.isBlank() -> BinderNameError.REQUIRED
        name.trim().length > NAME_MAX -> BinderNameError.TOO_LONG
        else -> null
    }

    /** [list] with the item at [from] moved to [to]; the same list when either index is out of range. */
    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }
}

/**
 * The evolution lines the server knows, built from the `evolvesFrom` of its cards (name to name). A card has a
 * known line when it says what it evolves from, or when another card evolves from it. Everything else
 * (Trainers, Energies, a Pokémon the data does not describe) is unknown: nothing is deduced (RM-BND-06).
 */
class LineageIndex(cards: Collection<CatalogCard>) {
    private val parents: Map<String, String> = cards
        .filter { it.category == CardCategory.POKEMON }
        .mapNotNull { card -> card.evolvesFrom?.let { baseName(card.name) to baseName(it) } }
        // A name with several parents keeps the first in alphabetical order, whatever the order of the cards.
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, names) -> names.min() }
    private val known: Set<String> = parents.keys + parents.values

    fun isKnown(card: CatalogCard): Boolean =
        card.category == CardCategory.POKEMON && baseName(card.name) in known

    /** The first name of the line (`Eevee` for Vaporeon). */
    fun rootOf(card: CatalogCard): String = climb(card).first

    /** 0 for the first of the line, then one more for each evolution. */
    fun stageOf(card: CatalogCard): Int = climb(card).second

    // Goes up the line from the card: the first name and the number of steps taken.
    private fun climb(card: CatalogCard): Pair<String, Int> {
        var name = baseName(card.name)
        var steps = 0
        while (steps < MAX_STAGES) {
            name = parents[name] ?: break
            steps++
        }
        return name to steps
    }

    companion object {
        private const val MAX_STAGES = 8
        private val SUFFIXES = listOf(" vmax", " vstar", " gx", " ex", " v")

        /** The name without the mark of a special card: `Umbreon ex` is an Umbreon. */
        fun baseName(name: String): String {
            val lower = name.trim().lowercase()
            val suffix = SUFFIXES.firstOrNull { lower.endsWith(it) }
            return if (suffix == null) lower else lower.dropLast(suffix.length)
        }
    }
}

/** The temporary sorts of a binder (RM-BND-05, RM-BND-06): deterministic, and they never change the order saved. */
object BinderSorting {

    fun sort(
        entries: List<BinderEntry>,
        sort: BinderSort,
        lineage: LineageIndex
    ): List<BinderEntry> = when (sort) {
        BinderSort.CUSTOM -> entries.sortedBy { it.position }

        BinderSort.NUMBER -> entries.sortedWith(byNumber)

        // Known lines first, grouped and in order of evolution; the rest follows, by number.
        BinderSort.LINEAGE -> {
            val keys = entries.associate { it.id to lineageKey(it, lineage) }
            entries.sortedWith(
                compareBy<BinderEntry> { keys.getValue(it.id).known }
                    .thenBy { keys.getValue(it.id).root }
                    .thenBy { keys.getValue(it.id).stage }
                    .then(byNumber)
            )
        }

        BinderSort.NAME -> entries.sortedWith(compareBy<BinderEntry> { nameOf(it) }.then(byNumber))

        // By extension (personal cards last), then number: the order of the printed sets.
        BinderSort.SET -> entries.sortedWith(
            compareBy<BinderEntry> { it.possession.card.setName == null }
                .thenBy { it.possession.card.setName.orEmpty().lowercase() }
                .then(byNumber)
        )

        // Commonest first, in the order of the known rarities; an unknown rarity goes last.
        BinderSort.RARITY -> entries.sortedWith(
            compareBy<BinderEntry> {
                rarityRank(it)
            }.then(byNumber)
        )

        BinderSort.FINISH -> entries.sortedWith(
            compareBy<BinderEntry> { it.possession.finish.ordinal }.then(byNumber)
        )

        // The national Pokédex number; Trainer and Energy cards (none) go last.
        BinderSort.POKEDEX -> entries.sortedWith(
            compareBy<BinderEntry> {
                it.possession.card.pokedexNumbers.minOrNull() ?: Int.MAX_VALUE
            }.then(byNumber)
        )
    }

    private class LineageKey(val known: Int, val root: String, val stage: Int)

    private fun lineageKey(entry: BinderEntry, lineage: LineageIndex): LineageKey {
        val card = entry.possession.card
        return if (lineage.isKnown(card)) {
            LineageKey(0, lineage.rootOf(card), lineage.stageOf(card))
        } else {
            LineageKey(1, "", 0)
        }
    }

    /** Cards (not possessions) with a known line, out of the cards of the binder. */
    fun coverage(entries: List<BinderEntry>, lineage: LineageIndex): LineageCoverage {
        val cards = entries.map { it.possession.card }.distinctBy { it.id }
        return LineageCoverage(cards.count { lineage.isKnown(it) }, cards.size)
    }

    // The number printed on the card (`133/165` sorts as 133); a card with no usable number goes last.
    private fun numberOf(entry: BinderEntry): Int =
        entry.possession.card.collectorNumber?.takeWhile { it.isDigit() }?.toIntOrNull()
            ?: Int.MAX_VALUE

    private fun nameOf(entry: BinderEntry) = entry.possession.card.name.lowercase()

    private fun rarityRank(entry: BinderEntry): Int {
        val rarity = entry.possession.card.rarity ?: return Int.MAX_VALUE
        val index = CardQuery.KNOWN_RARITIES.indexOfFirst { it.equals(rarity, ignoreCase = true) }
        return if (index < 0) CardQuery.KNOWN_RARITIES.size else index
    }

    private val byNumber: Comparator<BinderEntry> = compareBy<BinderEntry> { numberOf(it) }
        .thenBy { it.possession.card.setName.orEmpty().lowercase() }
        .thenBy { it.possession.card.name.lowercase() }
        .thenBy { it.possession.finish.ordinal }
        .thenBy { it.id }
}

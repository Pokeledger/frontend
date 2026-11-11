package ca.cstjean.pokeledger.domain.binders

import ca.cstjean.pokeledger.domain.inventory.Possession

/**
 * How the cards of a binder are listed (RM-BND-05). [CUSTOM] is the personal order, saved on the server; the
 * others are temporary views that never touch it: collector number, evolution line, and (P2A26E1-147) name,
 * extension then number, rarity (commonest first), finish, and national Pokédex number.
 */
enum class BinderSort(val apiValue: String) {
    CUSTOM("custom"),
    NUMBER("number"),
    LINEAGE("lineage"),
    NAME("name"),
    SET("set"),
    RARITY("rarity"),
    FINISH("finish"),
    POKEDEX("pokedex");

    companion object {
        fun fromApi(value: String?): BinderSort? = entries.firstOrNull { it.apiValue == value }
    }
}

/** A binder in the list. [possessionIds] only tells which possessions of one card it holds (see the contract). */
data class BinderSummary(
    val id: String,
    val name: String,
    val cardCount: Int,
    val possessionIds: Set<String> = emptySet()
)

/**
 * One possession placed in a binder (RM-BND-03): the quantity is the one owned, never a copy.
 * [position] is the place in the personal order, whatever sort the binder is shown in.
 */
data class BinderEntry(val id: String, val possession: Possession, val position: Int)

/**
 * How many cards of a binder have a known evolution line (RM-BND-06): the rest are listed by number, and the
 * screen says so. [known] never exceeds [total].
 */
data class LineageCoverage(val known: Int, val total: Int)

/** A binder with its cards in the order of [sort]. [coverage] is only given for the lineage sort. */
data class Binder(
    val id: String,
    val name: String,
    val sort: BinderSort,
    val entries: List<BinderEntry>,
    val coverage: LineageCoverage? = null
)

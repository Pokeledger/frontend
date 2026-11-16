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
    val possessionIds: Set<String> = emptySet(),
    /** `#RRGGBB` from [BinderColors], or null for the default colour (N1). */
    val color: String? = null,
    /** Grows with every change; sent back with each change to detect another phone's (O3, N1). */
    val revision: Int = 0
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
    val coverage: LineageCoverage? = null,
    val color: String? = null,
    val revision: Int = 0
)

/**
 * The colours a binder can take (N1, choice of the PO: a fixed palette rather than a free picker). Each is dark
 * enough to carry white text and bright enough to show on the dark theme's surfaces. Null is the default colour
 * of the theme.
 */
object BinderColors {
    val palette: List<String> = listOf(
        "#C62828", // red
        "#D84315", // orange
        "#9E6A00", // amber
        "#2E7D32", // green
        "#00796B", // teal
        "#1565C0", // blue
        "#4527A0", // indigo
        "#6A1B9A", // purple
        "#AD1457", // pink
        "#5D4037" // brown
    )

    fun isValid(color: String?): Boolean = color == null || color in palette
}

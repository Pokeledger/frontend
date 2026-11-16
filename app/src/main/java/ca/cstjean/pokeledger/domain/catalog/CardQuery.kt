package ca.cstjean.pokeledger.domain.catalog

/** What the search text means. The backend keeps these criteria distinct (P2A26E1-16). */
enum class SearchField { NAME, POKEDEX_NUMBER, COLLECTOR_NUMBER }

enum class SearchInputError { NAME_TOO_LONG, INVALID_POKEDEX_NUMBER, INVALID_COLLECTOR_NUMBER }

/**
 * Criteria of `GET /cards` (docs/api/inventory.md). Every criterion is optional; a blank query lists the
 * whole catalog, page by page. [rarity] is compared exactly (without regard to case) by the server.
 */
data class CardQuery(
    val text: String = "",
    val field: SearchField = SearchField.NAME,
    val setId: String? = null,
    val rarity: String? = null,
    val finish: Finish? = null,
    val category: CardCategory? = null,
    /** National Pokédex number of the Pokémon filter; combined with every other criterion. */
    val pokemon: Int? = null
) {
    val trimmed: String get() = text.trim()

    val pokedexNumber: Int?
        get() = trimmed.takeIf { this.field == SearchField.POKEDEX_NUMBER && it.isNotEmpty() }
            ?.takeIf { it.length <= MAX_POKEDEX_DIGITS && it.all(Char::isDigit) }
            ?.toInt()?.takeIf { it in 1..MAX_POKEDEX_NUMBER }

    val hasFilter: Boolean
        get() = setId != null || rarity != null || finish != null || category != null ||
            pokemon != null

    /** The one Pokédex number to send: the Pokémon filter, or the number typed in the search. */
    val pokedexFilter: Int? get() = pokemon ?: pokedexNumber

    /** The Pokémon filter and a typed Pokédex number disagree: no card can match both. */
    val isContradictory: Boolean
        get() = pokemon != null && pokedexNumber != null && pokemon != pokedexNumber

    /** The error of the text for its [field], or null when it can be sent. */
    fun validate(): SearchInputError? {
        val value = trimmed
        return when {
            value.isEmpty() -> null

            field == SearchField.NAME ->
                SearchInputError.NAME_TOO_LONG.takeIf { value.length > MAX_NAME_LENGTH }

            field == SearchField.POKEDEX_NUMBER ->
                SearchInputError.INVALID_POKEDEX_NUMBER.takeIf { pokedexNumber == null }

            else -> SearchInputError.INVALID_COLLECTOR_NUMBER.takeUnless {
                value.length <= MAX_COLLECTOR_NUMBER_LENGTH &&
                    value.all { it.isLetterOrDigit() || it == '/' || it == '-' }
            }
        }
    }

    companion object {
        const val MAX_NAME_LENGTH = 100

        // National Pokédex size in November 2026 (Pecharunt, no. 1025).
        const val MAX_POKEDEX_NUMBER = 1025
        const val MAX_COLLECTOR_NUMBER_LENGTH = 16
        private const val MAX_POKEDEX_DIGITS = 4

        /**
         * Rarities offered by the rarity filter, as the provider writes them. Provisional list: the backend
         * has no route for the rarities of the catalog yet.
         */

        // The « Secrètes » choice of the catalogue: sent as `secret=true` (O1, choice of the PO).
        const val SECRET = "secret"

        val KNOWN_RARITIES = listOf(
            "Common",
            "Uncommon",
            "Rare",
            "Double Rare",
            "Illustration Rare",
            "Special Illustration Rare",
            "Promo"
        )
    }
}

/** "133", "0133" and "133/165" all designate collector number 133. */
fun sameCollectorNumber(query: String, number: String?): Boolean {
    if (number == null) return false
    fun normalize(value: String) = value.trim().substringBefore('/').trimStart('0').lowercase()
    val wanted = normalize(query)
    return number.equals(query.trim(), ignoreCase = true) ||
        (wanted.isNotEmpty() && normalize(number) == wanted)
}

package ca.cstjean.pokeledger.ui.catalogue

import ca.cstjean.pokeledger.R

/** What the search text means. The backend keeps these filters distinct (P2A26E1-16). */
enum class CatalogueSearchField(val labelRes: Int, val hintRes: Int) {
    Name(R.string.search_field_name, R.string.search_hint_name),
    PokedexNumber(R.string.search_field_pokedex, R.string.search_hint_pokedex),
    CollectionNumber(R.string.search_field_collection, R.string.search_hint_collection)
}

enum class CatalogueSearchInputError(val labelRes: Int, val limit: Int) {
    NameTooLong(R.string.search_error_name, MAX_NAME_LENGTH),
    InvalidPokedexNumber(R.string.search_error_pokedex, MAX_POKEDEX_NUMBER),
    InvalidCollectionNumber(R.string.search_error_collection, MAX_COLLECTION_NUMBER_LENGTH)
}

/**
 * Server-side search criteria. A blank text with no filter is not a search: the screen shows the
 * extensions instead, and the backend answers an empty list.
 */
data class CatalogueSearchQuery(
    val text: String = "",
    val field: CatalogueSearchField = CatalogueSearchField.Name,
    val extensionId: String? = null,
    val category: CardCategory? = null
) {
    val isBlank: Boolean get() = text.isBlank() && extensionId == null && category == null

    val pokedexNumber: Int?
        get() = text.trim().takeIf { this.field == CatalogueSearchField.PokedexNumber }
            ?.takeIf { it.length <= MAX_POKEDEX_DIGITS && it.all(Char::isDigit) }
            ?.toInt()?.takeIf { it in 1..MAX_POKEDEX_NUMBER }

    fun validate(): CatalogueSearchInputError? {
        val value = text.trim()
        return when {
            value.isEmpty() -> null

            field == CatalogueSearchField.Name ->
                CatalogueSearchInputError.NameTooLong.takeIf { value.length > MAX_NAME_LENGTH }

            field == CatalogueSearchField.PokedexNumber ->
                CatalogueSearchInputError.InvalidPokedexNumber.takeIf { pokedexNumber == null }

            else -> CatalogueSearchInputError.InvalidCollectionNumber.takeUnless {
                value.length <= MAX_COLLECTION_NUMBER_LENGTH &&
                    value.all { it.isLetterOrDigit() || it == '/' || it == '-' }
            }
        }
    }
}

/** "133", "0133" and "133/165" all designate collection number 133. */
internal fun sameCollectionNumber(query: String, number: String?): Boolean {
    if (number == null) return false
    fun normalize(value: String) = value.trim().substringBefore('/').trimStart('0').lowercase()
    val wanted = normalize(query)
    return number.equals(query.trim(), ignoreCase = true) ||
        (wanted.isNotEmpty() && normalize(number) == wanted)
}

const val MAX_NAME_LENGTH = 100

// National Pokédex size in November 2026 (Pecharunt, no. 1025).
const val MAX_POKEDEX_NUMBER = 1025
const val MAX_COLLECTION_NUMBER_LENGTH = 16
private const val MAX_POKEDEX_DIGITS = 4

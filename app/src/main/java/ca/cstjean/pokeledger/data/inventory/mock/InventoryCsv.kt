package ca.cstjean.pokeledger.data.inventory.mock

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.common.mock.StoredPossession

private const val HEADER =
    "pokeledger_card_id,finish,quantity,set_name,number,name,variant,language,game"
private const val EXTERNAL_COLUMN_COUNT = 6
private const val NEWLINE = "\r\n"

internal fun inventoryCsv(
    possessions: List<StoredPossession>,
    cardOf: (String) -> CatalogCardDto?
): String = buildString {
    append(HEADER).append(NEWLINE)
    possessions.sortedWith(compareBy({ it.cardId }, { it.finish })).forEach { possession ->
        val card = cardOf(possession.cardId)?.takeUnless {
            it.isLocal || it.setId == MockCatalogData.SET_SCENARIOS
        }
        // Same as Core: variant, language and game stay empty (a possession does not carry them), otherwise
        // the import refuses the line as an external representation (UNSUPPORTED_CARD_REPRESENTATION).
        val external = if (card?.setName != null && card.number != null) {
            listOf(card.setName, card.number, card.name, "", "", "")
        } else {
            List(EXTERNAL_COLUMN_COUNT) { "" }
        }
        val internal = listOf(possession.cardId, possession.finish, possession.quantity.toString())
        append((internal + external).joinToString(",", transform = ::csvField)).append(NEWLINE)
    }
}

private fun csvField(value: String): String =
    if (value.any { it in ",\"\r\n" }) "\"${value.replace("\"", "\"\"")}\"" else value

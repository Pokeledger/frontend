package ca.cstjean.pokeledger.data.collection.mock

import ca.cstjean.pokeledger.domain.catalog.Finish

/**
 * The columns of an import file, as Core reads them (`import-csv.ts`, docs/api/inventory.md): the export of
 * PokeLedger (`pokeledger_card_id`, `finish`…) and the alias names of the CollectHolo and Collectr style files
 * (`product_name`, `collector_number`, `printing_variance`). Columns found by name, in any order; the others are
 * ignored, never guessed.
 */
internal class ImportColumns private constructor(private val names: List<String>) {
    private fun indexOf(vararg aliases: String) = names.indexOfFirst { it in aliases }

    private val id = indexOf("pokeledger_card_id", "cardex_id")
    private val set = indexOf("set_name")
    private val number = indexOf("number", "collector_number")
    private val name = indexOf("name", "product_name")
    private val finish = indexOf("finish", "printing_variance")
    private val quantity = indexOf("quantity")
    private val variant = indexOf("variant")
    private val grade = indexOf("grade")
    private val language = indexOf("language")
    private val game = indexOf("game")
    private val kind = indexOf("product_kind")

    val count get() = names.size

    /** Without a finish, a quantity and a card identity, the file cannot be read (`400 INVALID_IMPORT`). */
    private val usable =
        finish >= 0 && quantity >= 0 && (id >= 0 || (set >= 0 && number >= 0 && name >= 0))

    fun read(fields: List<String>): ImportLine {
        fun at(index: Int) = fields.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() }
        val rawFinish = at(finish)?.lowercase()
        val normalized = when (rawFinish) {
            "holofoil" -> "holo"
            "reverseholofoil" -> "reverse"
            else -> rawFinish
        }
        val amount = at(quantity)?.takeIf { text -> text.all { it in '0'..'9' } }?.toLongOrNull()
        val language = at(language)
        val game = at(game)
        val kind = at(kind)
        val unsupported = at(variant) != null || at(grade) != null ||
            (language != null && !language.equals("en", ignoreCase = true)) ||
            (game != null && !game.lowercase().let { it == "pokemon" || it == "pokémon" }) ||
            (kind != null && !kind.equals("card", ignoreCase = true))
        return ImportLine(
            cardId = at(id),
            setName = at(set),
            number = at(number),
            name = at(name),
            finish = normalized?.takeIf { Finish.fromApi(it) != null },
            quantity = amount?.takeIf { it in 1..Int.MAX_VALUE }?.toInt(),
            wrongColumnCount = fields.size != names.size,
            unsupported = unsupported
        )
    }

    companion object {
        /** Null when the header is unreadable: duplicate or empty names, or a required column is missing. */
        fun of(header: String): ImportColumns? {
            val names = splitCsv(header.removePrefix("")).map { it.trim().lowercase() }
            val columns = ImportColumns(names)
            return columns.takeIf {
                names.toSet().size == names.size && "" !in names && it.usable
            }
        }

        /** Splits one CSV line, with `"` quoting and `""` escapes (the export format). */
        fun splitCsv(line: String): List<String> {
            val columns = mutableListOf<String>()
            val current = StringBuilder()
            var quoted = false
            var index = 0
            while (index < line.length) {
                val char = line[index]
                when {
                    quoted && char == '"' && line.getOrNull(index + 1) == '"' -> {
                        current.append('"')
                        index++
                    }

                    char == '"' -> quoted = !quoted

                    char == ',' && !quoted -> {
                        columns += current.toString()
                        current.clear()
                    }

                    else -> current.append(char)
                }
                index++
            }
            columns += current.toString()
            return columns
        }
    }
}

/** One data line of an import file: what it says, before any card is looked up. */
internal data class ImportLine(
    val cardId: String?,
    val setName: String?,
    val number: String?,
    val name: String?,
    val finish: String?,
    val quantity: Int?,
    val wrongColumnCount: Boolean,
    /** An attribute Core does not model (variant, grade, other language or game, sealed product). */
    val unsupported: Boolean
) {
    /** Core's first refusal, in its order, or null when the line can be matched to a card. */
    fun refusal(): String? = when {
        wrongColumnCount -> "INVALID_COLUMN_COUNT"

        cardId == null && (setName == null || number == null || name == null) ->
            "MISSING_CARD_IDENTITY"

        finish == null -> "INVALID_FINISH"

        quantity == null -> "INVALID_QUANTITY"

        unsupported -> "UNSUPPORTED_CARD_REPRESENTATION"

        else -> null
    }
}

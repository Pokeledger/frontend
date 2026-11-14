package ca.cstjean.pokeledger.domain.scan

import ca.cstjean.pokeledger.domain.catalog.MatchQuery

/**
 * One line of text found by the OCR. [top] and [height] are fractions of the photo height (0 is the top
 * edge), so the parser does not depend on the camera resolution.
 */
data class OcrLine(val text: String, val top: Float, val height: Float)

/** What the OCR output tells about the card in front of the camera. */
sealed interface ScanReading {
    /** Nothing readable: a blank, dark or very blurred photo. */
    data object NoText : ScanReading

    /** Some text, but no card name or Pokédex number to search with. */
    data object Unreadable : ScanReading

    data class Read(val query: MatchQuery) : ScanReading
}

/**
 * Turns the text lines of an English Pokémon card into a [MatchQuery]. Nothing is guaranteed to be
 * printed or readable, so every field is optional (see docs/prototypes/ocr-prototype.md):
 * - the name is the largest text in the top quarter of the photo, without the stage label, the HP and
 *   the "Evolves from" line;
 * - the collector number is the `133/165` pattern, looked for first in the lower part of the card;
 * - the Pokédex number comes from the "No. 133" start of the species line, when the card has one.
 */
object CardTextParser {
    private const val MIN_CHARACTERS = 4
    private const val NAME_ZONE_BOTTOM = 0.25f
    private const val FOOTER_ZONE_TOP = 0.55f
    private const val MIN_NAME_LETTERS = 3
    private const val NAME_MAX = 100
    private const val POKEDEX_MAX = 1500

    private val collectorNumber = Regex("""\b([A-Z]{0,3}\d{1,4})\s*/\s*([A-Z]{0,3}\d{1,4})\b""")
    private val pokedexNumber = Regex("""^\W*No\.?\s*(\d{1,4})\b""", RegexOption.IGNORE_CASE)
    private val stageLabel = Regex(
        """\b(basic|stage\s*[12])\b\s*(pok[eé]mon)?""",
        RegexOption.IGNORE_CASE
    )
    private val hitPoints = Regex("""\bHP\s*\d+|\d+\s*HP\b""", RegexOption.IGNORE_CASE)
    private val evolvesFrom = Regex("""^\W*evolves\s+from\b""", RegexOption.IGNORE_CASE)
    private val energy = Regex("""\benergy\b""", RegexOption.IGNORE_CASE)
    private val letters = Regex("""\p{L}""")

    fun read(lines: List<OcrLine>): ScanReading {
        val text = lines.filter { it.text.isNotBlank() }
        val characters = text.sumOf { line -> line.text.count { it.isLetterOrDigit() } }
        if (characters < MIN_CHARACTERS) return ScanReading.NoText
        val name = findName(text)
        val dex = findPokedexNumber(text)
        return if (name == null && dex == null) {
            ScanReading.Unreadable
        } else {
            ScanReading.Read(MatchQuery(name, findCollectorNumber(text), dex))
        }
    }

    // The name is printed in the biggest letters of the top of the card.
    private fun findName(lines: List<OcrLine>): String? = lines
        .filter { it.top <= NAME_ZONE_BOTTOM && !evolvesFrom.containsMatchIn(it.text) }
        .mapNotNull { line -> cleanName(line.text)?.let { line to it } }
        .sortedWith(
            compareByDescending<Pair<OcrLine, String>> {
                it.first.height
            }.thenBy { it.first.top }
        )
        .firstOrNull()
        ?.second

    private fun cleanName(raw: String): String? {
        // "Basic Fire Energy" is a name: the stage label only exists on Pokémon cards.
        val unstaged = if (energy.containsMatchIn(raw)) raw else raw.replace(stageLabel, " ")
        val cleaned = unstaged
            .replace(hitPoints, " ")
            .replace(Regex("""[^\p{L}\p{N}'’.:\- ]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', ':', '-')
        return cleaned.take(NAME_MAX).takeIf { letters.findAll(it).count() >= MIN_NAME_LETTERS }
    }

    private fun findCollectorNumber(lines: List<OcrLine>): String? {
        val footer = lines.filter { it.top >= FOOTER_ZONE_TOP }
        return (footer + lines).firstNotNullOfOrNull { line ->
            collectorNumber.find(line.text)?.let { "${it.groupValues[1]}/${it.groupValues[2]}" }
        }
    }

    private fun findPokedexNumber(lines: List<OcrLine>): Int? = lines.firstNotNullOfOrNull { line ->
        pokedexNumber.find(line.text.trim())?.groupValues?.get(1)?.toIntOrNull()
            ?.takeIf { it in 1..POKEDEX_MAX }
    }
}

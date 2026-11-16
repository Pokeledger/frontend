package ca.cstjean.pokeledger.domain.scan

import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTextParserTest {
    private fun line(text: String, top: Float, height: Float = 0.03f) = OcrLine(text, top, height)

    private fun query(vararg lines: OcrLine): MatchQuery {
        val result = CardTextParser.read(lines.toList())
        assertTrue("Read expected, got $result", result is ScanReading.Read)
        return (result as ScanReading.Read).query
    }

    @Test
    fun aModernCard_givesNameAndCollectorNumber() {
        val result = query(
            line("Basic", 0.04f, 0.015f),
            line("Eevee", 0.05f, 0.04f),
            line("HP 60", 0.05f, 0.03f),
            line("133/165", 0.95f, 0.02f)
        )

        assertEquals(MatchQuery("Eevee", "133/165", null), result)
    }

    @Test
    fun theSpeciesLine_isIgnored() {
        val result = query(
            line("Eevee", 0.05f, 0.04f),
            line("NO. 133 Evolution Pokémon HT: 1'00\" WT: 14.3 lbs.", 0.52f, 0.015f),
            line("133/165", 0.95f, 0.02f)
        )

        assertNull(result.pokedexNumber)
        assertEquals("133/165", result.collectorNumber)
    }

    @Test
    fun aStage1Card_dropsTheStageLabelAndTheEvolvesFromLine() {
        val result = query(
            line("STAGE 1", 0.03f, 0.012f),
            line("Evolves from Eevee", 0.045f, 0.012f),
            line("Vaporeon", 0.06f, 0.04f),
            line("HP130", 0.06f, 0.03f)
        )

        assertEquals("Vaporeon", result.name)
    }

    @Test
    fun theBiggestTextOfTheTopOfTheCard_isTheName() {
        val result = query(
            line("Pokémon V rule", 0.02f, 0.01f),
            line("Umbreon ex", 0.07f, 0.05f)
        )

        assertEquals("Umbreon ex", result.name)
    }

    @Test
    fun textBelowTheTopQuarter_isNotTheName() {
        val result = CardTextParser.read(
            listOf(
                line("Quick Attack 30", 0.60f, 0.03f),
                line("133/165", 0.95f, 0.02f)
            )
        )

        assertEquals(ScanReading.Read(MatchQuery(collectorNumber = "133/165")), result)
    }

    @Test
    fun theCollectorNumberIsLookedForInTheFooterFirst() {
        val result = query(
            line("Pikachu", 0.05f, 0.04f),
            line("Weakness 2/3", 0.30f, 0.02f),
            line("025/165", 0.94f, 0.02f)
        )

        assertEquals("025/165", result.collectorNumber)
    }

    @Test
    fun aCollectorNumberWithLetters_isKeptWithoutSpaces() {
        val result = query(line("Pikachu", 0.05f, 0.04f), line("TG05 / TG30", 0.94f, 0.02f))

        assertEquals("TG05/TG30", result.collectorNumber)
    }

    @Test
    fun withoutACollectorNumber_itIsNull() {
        assertNull(query(line("Pikachu", 0.05f, 0.04f)).collectorNumber)
    }

    @Test
    fun aPokedexNumberOutOfRange_isIgnored() {
        val result = query(
            line("Eevee", 0.05f, 0.04f),
            line("No. 99999 Pokémon", 0.5f, 0.02f),
            line("No. 0 Pokémon", 0.52f, 0.02f)
        )

        assertNull(result.pokedexNumber)
    }

    @Test
    fun theWordNoInsideAnAttackText_isNotAPokedexNumber() {
        val result = query(
            line("Eevee", 0.05f, 0.04f),
            line("Attack does no 20 damage", 0.62f, 0.02f)
        )

        assertNull(result.pokedexNumber)
    }

    @Test
    fun aPokedexNumberWithoutAName_isNotUsedToSearch() {
        assertEquals(
            ScanReading.Unreadable,
            CardTextParser.read(listOf(line("No. 25 Mouse Pokemon", 0.5f)))
        )
    }

    @Test
    fun anEnergyCard_keepsItsEnglishName() {
        assertEquals("Basic Fire Energy", query(line("Basic Fire Energy", 0.06f, 0.04f)).name)
    }

    @Test
    fun aVeryLongName_isCutToTheServerLimit() {
        val result = query(line("A".repeat(300), 0.05f, 0.04f))

        assertEquals(100, result.name!!.length)
    }

    @Test
    fun noLines_orBlankOnes_areNoText() {
        assertEquals(ScanReading.NoText, CardTextParser.read(emptyList()))
        assertEquals(ScanReading.NoText, CardTextParser.read(listOf(line("   ", 0.1f))))
    }

    @Test
    fun aFewStrayCharacters_areNoText() {
        assertEquals(
            ScanReading.NoText,
            CardTextParser.read(listOf(line("-.|", 0.1f), line("1a", 0.2f)))
        )
    }

    @Test
    fun textWithoutAnyName_isUnreadable() {
        val result = CardTextParser.read(
            listOf(line("12", 0.05f), line("5 5", 0.07f), line("HP 120", 0.06f))
        )

        assertEquals(ScanReading.Unreadable, result)
        assertTrue(result !is ScanReading.Read)
    }

    @Test
    fun aCollectorNumberAlone_isEnoughToSearch() {
        val result = CardTextParser.read(listOf(line("133/165", 0.95f, 0.02f), line("ab", 0.05f)))

        assertEquals(ScanReading.Read(MatchQuery(collectorNumber = "133/165")), result)
    }

    @Test
    fun aCollectorNumberOfFourDigits_isKept() {
        val result = query(
            line("Eevee", 0.05f, 0.04f),
            line("1234/1500", 0.95f, 0.02f)
        )

        assertEquals("1234/1500", result.collectorNumber)
    }

    @Test
    fun shortNamesAndShortCollectorNumbers_areStillUsable() {
        assertEquals("Mew", query(line("Mew", 0.06f)).name)
        assertEquals("5/62", query(line("5/62", 0.94f)).collectorNumber)
        assertNull(query(line("Eevee", 0.06f), line("2/3 damage", 0.4f)).collectorNumber)
    }
}

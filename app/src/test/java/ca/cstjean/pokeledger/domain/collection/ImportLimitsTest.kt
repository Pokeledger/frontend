package ca.cstjean.pokeledger.domain.collection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Limits of Core v0.3.3 (P2A26E1-215): 100 000 data lines and 32 MiB, checked before sending. */
class ImportLimitsTest {
    private val header = "pokeledger_card_id,finish,quantity,name,set_name,collection_number"
    private val row = "sv3pt5-133,holo,1,Eevee,151,133/165"

    private fun csv(rows: Int, end: String = "\n") = buildString {
        append(header).append(end)
        repeat(rows) { append(row).append(end) }
    }.toByteArray()

    @Test
    fun theLimits_areThoseOfCore() {
        assertEquals(100_000, ImportLimits.MAX_LINES)
        assertEquals(32 * 1024 * 1024, ImportLimits.MAX_BYTES)
    }

    @Test
    fun anExportOf100000Lines_isAccepted_andOneMoreIsRefused() {
        val exported = csv(ImportLimits.MAX_LINES)
        assertTrue(exported.size < ImportLimits.MAX_BYTES)
        assertFalse(ImportLimits.isTooLarge(exported))
        assertTrue(ImportLimits.isTooLarge(csv(ImportLimits.MAX_LINES + 1)))
    }

    @Test
    fun aFileOverTheByteLimit_isRefused_whateverItsLines() {
        assertTrue(ImportLimits.isTooLarge(ByteArray(ImportLimits.MAX_BYTES + 1)))
        assertFalse(ImportLimits.isTooLarge(ByteArray(ImportLimits.MAX_BYTES)))
    }

    @Test
    fun dataLines_skipTheHeaderAndBlankLines_withEveryLineEnding() {
        assertEquals(3, ImportLimits.dataLines(csv(3)))
        assertEquals(3, ImportLimits.dataLines(csv(3, "\r\n")))
        assertEquals(3, ImportLimits.dataLines(csv(3, "\r")))
        // No line ending after the last row, blank lines, spaces and tabs only.
        assertEquals(2, ImportLimits.dataLines("$header\n$row\n\n  \t\n\r\n$row".toByteArray()))
        assertEquals(0, ImportLimits.dataLines(header.toByteArray()))
        assertEquals(0, ImportLimits.dataLines(ByteArray(0)))
    }

    @Test
    fun dataLines_countAsLineSequenceDoes_withAccentsAndQuotes() {
        val text = "$header\r\nsv3pt5-133,holo,1,\"Évoli, \"\"promo\"\"\",151,133/165\n\n" +
            "xy1-1,normal,2,Pokémon,X,1\n"
        val expected = text.lineSequence().drop(1).count { it.isNotBlank() }
        assertEquals(expected, ImportLimits.dataLines(text.toByteArray()))
    }
}

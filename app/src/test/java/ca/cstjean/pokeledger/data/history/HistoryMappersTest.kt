package ca.cstjean.pokeledger.data.history

import ca.cstjean.pokeledger.data.history.remote.HistoryCardDto
import ca.cstjean.pokeledger.data.history.remote.HistoryEventDto
import ca.cstjean.pokeledger.data.history.remote.HistoryPageDto
import ca.cstjean.pokeledger.data.history.remote.ImportSummaryDto
import ca.cstjean.pokeledger.domain.history.CardMovement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** An event the app cannot show is skipped: the rest of the page still shows. */
class HistoryMappersTest {
    private val at = "2026-11-10T14:22:05.000Z"
    private val card = HistoryCardDto("c1", "Eevee")

    private fun movement(
        type: String = "acquisition",
        occurredAt: String = at,
        card: HistoryCardDto? = this.card,
        finish: String? = "holo",
        delta: Int? = 1
    ) = HistoryEventDto(1, type, occurredAt, card, finish, null, delta)

    @Test
    fun aCompleteMovement_isMapped() {
        val event = movement().toDomain() as CardMovement

        assertEquals("Eevee", event.card.name)
        assertEquals(1, event.quantityDelta)
        assertNull(event.previousFinish)
    }

    @Test
    fun theScanMarker_isKeptOnAnAcquisitionOnly_andAbsentMeansNotScanned() {
        assertEquals(true, (movement().copy(scanned = true).toDomain() as CardMovement).scanned)
        assertEquals(false, (movement().toDomain() as CardMovement).scanned)
        assertEquals(false, (movement().copy(scanned = false).toDomain() as CardMovement).scanned)
        val removal = movement(type = "removal", delta = -1).copy(scanned = true)
        assertEquals(false, (removal.toDomain() as CardMovement).scanned)
    }

    @Test
    fun anUnknownType_aMissingField_orAnUnreadableDate_isSkipped() {
        assertNull(movement(type = "restoration").toDomain())
        assertNull(movement(card = null).toDomain())
        assertNull(movement(finish = null).toDomain())
        assertNull(movement(finish = "gold").toDomain())
        assertNull(movement(delta = null).toDomain())
        assertNull(movement(occurredAt = "yesterday").toDomain())
    }

    @Test
    fun anImportWithoutItsSummary_isSkipped_andOneWithIt_isKept() {
        assertNull(HistoryEventDto(2, "import", at).toDomain())
        assertNotNull(
            HistoryEventDto(2, "import", at, summary = ImportSummaryDto(1, 1, 0, 0)).toDomain()
        )
    }

    @Test
    fun aPage_keepsTheOrderOfTheServer_andItsCursor() {
        val page = HistoryPageDto(
            listOf(
                movement().copy(id = 5),
                movement(type = "other").copy(id = 4),
                movement().copy(id = 3)
            ),
            "next"
        ).toDomain()

        assertEquals(listOf(5, 3), page.events.map { it.id })
        assertEquals("next", page.nextCursor)
    }
}

package ca.cstjean.pokeledger.domain.catalog

import ca.cstjean.pokeledger.domain.common.PagedResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCardRulesTest {
    @Test
    fun nameOnly_isValid() {
        assertTrue(LocalCardRules.validate(LocalCardDraft(name = " Pikachu des Alpes ")).isEmpty())
    }

    @Test
    fun blankName_isRequired() {
        val errors = LocalCardRules.validate(LocalCardDraft(name = "   "))

        assertEquals(mapOf(LocalCardField.NAME to LocalCardError.REQUIRED), errors)
    }

    @Test
    fun tooLongFields_areReportedTogether() {
        val draft = LocalCardDraft(
            name = "a".repeat(LocalCardRules.NAME_MAX + 1),
            collectorNumber = "1".repeat(LocalCardRules.COLLECTOR_NUMBER_MAX + 1),
            rarity = "r".repeat(LocalCardRules.RARITY_MAX + 1)
        )

        assertEquals(
            mapOf(
                LocalCardField.NAME to LocalCardError.TOO_LONG,
                LocalCardField.COLLECTOR_NUMBER to LocalCardError.TOO_LONG,
                LocalCardField.RARITY to LocalCardError.TOO_LONG
            ),
            LocalCardRules.validate(draft)
        )
    }

    @Test
    fun maximumLengths_areAccepted() {
        val draft = LocalCardDraft(
            name = "a".repeat(LocalCardRules.NAME_MAX),
            collectorNumber = "1".repeat(LocalCardRules.COLLECTOR_NUMBER_MAX),
            rarity = "r".repeat(LocalCardRules.RARITY_MAX)
        )

        assertTrue(LocalCardRules.validate(draft).isEmpty())
    }

    @Test
    fun finishesAndCategories_areReadFromTheContractValues() {
        assertEquals(Finish.HOLO, Finish.fromApi("holo"))
        assertEquals(Finish.REVERSE, Finish.fromApi("reverse"))
        assertNull(Finish.fromApi("promo"))
        assertEquals(CardCategory.ENERGY, CardCategory.fromApi("energy"))
        assertNull(CardCategory.fromApi("item"))
    }

    @Test
    fun pagedResult_knowsWhetherMoreRemain() {
        assertTrue(
            PagedResult(emptyList<Int>(), page = 1, total = PagedResult.PAGE_SIZE + 1).hasMore
        )
        assertFalse(
            PagedResult(emptyList<Int>(), page = 2, total = PagedResult.PAGE_SIZE + 1).hasMore
        )
        assertFalse(PagedResult(emptyList<Int>(), page = 1, total = 0).hasMore)
    }
}

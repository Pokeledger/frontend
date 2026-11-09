package ca.cstjean.pokeledger.domain.binders

import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.Possession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BinderRulesTest {
    @Suppress("LongParameterList") // A test builder: every field has a default.
    private fun pokemon(
        id: String,
        name: String,
        number: String?,
        evolvesFrom: String? = null,
        category: CardCategory = CardCategory.POKEMON,
        setName: String? = "151"
    ) = CatalogCard(
        id = id,
        name = name,
        collectorNumber = number,
        setName = setName,
        category = category,
        rarity = "Common",
        availableFinishes = Finish.entries,
        isLocal = false,
        evolvesFrom = evolvesFrom
    )

    private val eevee = pokemon("eevee", "Eevee", "133/165")
    private val vaporeon = pokemon("vaporeon", "Vaporeon", "134/165", "Eevee")
    private val jolteon = pokemon("jolteon", "Jolteon", "135/165", "Eevee")
    private val umbreonEx = pokemon("umbreon-ex", "Umbreon ex", "161/131", "Eevee")
    private val pikachu = pokemon("pikachu", "Pikachu", "25/165")
    private val sticker =
        pokemon("sticker", "Energy Sticker", "159/165", category = CardCategory.TRAINER)
    private val noNumber = pokemon("local", "Mine", null, setName = null)

    private var next = 0

    private fun entry(card: CatalogCard, position: Int, finish: Finish = Finish.NORMAL) =
        BinderEntry(
            "e${next++}-${card.id}",
            Possession("p-${card.id}-$finish", card, finish, 1),
            position
        )

    private val lineage =
        LineageIndex(listOf(eevee, vaporeon, jolteon, umbreonEx, pikachu, sticker))

    @Test
    fun aName_needsTextAndAtMostTheLimit() {
        assertEquals(BinderNameError.REQUIRED, BinderRules.nameError(""))
        assertEquals(BinderNameError.REQUIRED, BinderRules.nameError("   "))
        assertNull(BinderRules.nameError("Famille Évoli"))
        assertNull(BinderRules.nameError("a".repeat(BinderRules.NAME_MAX)))
        assertNull(BinderRules.nameError("  " + "a".repeat(BinderRules.NAME_MAX) + "  "))
        assertEquals(
            BinderNameError.TOO_LONG,
            BinderRules.nameError("a".repeat(BinderRules.NAME_MAX + 1))
        )
    }

    @Test
    fun move_putsTheItemWhereAsked_andIgnoresWhatIsOutOfRange() {
        val list = listOf("a", "b", "c", "d")

        assertEquals(listOf("b", "c", "a", "d"), BinderRules.move(list, 0, 2))
        assertEquals(listOf("a", "d", "b", "c"), BinderRules.move(list, 3, 1))
        assertSame(list, BinderRules.move(list, 1, 1))
        assertSame(list, BinderRules.move(list, -1, 2))
        assertSame(list, BinderRules.move(list, 1, 4))
    }

    @Test
    fun theSortApiValues_roundTrip() {
        BinderSort.entries.forEach { assertEquals(it, BinderSort.fromApi(it.apiValue)) }
        assertNull(BinderSort.fromApi("random"))
        assertNull(BinderSort.fromApi(null))
    }

    @Test
    fun aLine_isKnownFromWhatEvolvesFromWhat_andNothingIsDeduced() {
        assertTrue(lineage.isKnown(eevee)) // others evolve from it
        assertTrue(lineage.isKnown(vaporeon))
        assertTrue(lineage.isKnown(umbreonEx)) // "Umbreon ex" is told what it evolves from
        assertFalse(lineage.isKnown(pikachu)) // no data: unknown, not "has no evolution"
        assertFalse(lineage.isKnown(sticker)) // never for a Trainer
        assertEquals("eevee", lineage.rootOf(vaporeon))
        assertEquals("eevee", lineage.rootOf(eevee))
        assertEquals(0, lineage.stageOf(eevee))
        assertEquals(1, lineage.stageOf(jolteon))
    }

    @Test
    fun aSpecialCard_isTheSameLineAsItsBaseName() {
        assertEquals("umbreon", LineageIndex.baseName("Umbreon ex"))
        assertEquals("pikachu", LineageIndex.baseName("Pikachu VMAX"))
        assertEquals("charizard", LineageIndex.baseName("Charizard GX"))
        assertEquals("mr. mime", LineageIndex.baseName("  Mr. Mime "))
    }

    @Test
    fun aLoopInTheData_doesNotHangTheSort() {
        val a = pokemon("a", "Aaa", "1", "Bbb")
        val b = pokemon("b", "Bbb", "2", "Aaa")
        val loop = LineageIndex(listOf(a, b))

        assertTrue(loop.stageOf(a) <= 8)
        assertTrue(loop.rootOf(a).isNotEmpty())
    }

    @Test
    fun aNameWithTwoParents_givesTheSameLineWhateverTheOrderOfTheCards() {
        val first = pokemon("x1", "Child", "1", "Zed")
        val second = pokemon("x2", "Child", "2", "Abe")

        val one = LineageIndex(listOf(first, second))
        val other = LineageIndex(listOf(second, first))

        assertEquals(one.rootOf(first), other.rootOf(first))
        assertEquals("abe", one.rootOf(first))
    }

    @Test
    fun custom_followsTheSavedPosition() {
        val entries = listOf(entry(vaporeon, 3), entry(eevee, 1), entry(jolteon, 2))

        val sorted = BinderSorting.sort(entries, BinderSort.CUSTOM, lineage)

        assertEquals(listOf(1, 2, 3), sorted.map { it.position })
    }

    @Test
    fun byNumber_usesThePrintedNumber_thenTheFinish_andLeavesACardWithoutANumberLast() {
        val holo = entry(eevee, 1, Finish.HOLO)
        val normal = entry(eevee, 2, Finish.NORMAL)
        val entries =
            listOf(entry(noNumber, 3), entry(jolteon, 4), holo, entry(vaporeon, 5), normal)

        val sorted = BinderSorting.sort(entries, BinderSort.NUMBER, lineage)

        assertEquals(
            listOf("eevee", "eevee", "vaporeon", "jolteon", "local"),
            sorted.map { it.possession.card.id }
        )
        assertEquals(
            listOf(Finish.NORMAL, Finish.HOLO),
            sorted.take(2).map {
                it.possession.finish
            }
        )
    }

    @Test
    fun byLineage_groupsTheKnownLines_inOrderOfEvolution_andFollowsWithTheRestByNumber() {
        val entries = listOf(
            entry(sticker, 1),
            entry(jolteon, 2),
            entry(pikachu, 3),
            entry(eevee, 4),
            entry(umbreonEx, 5),
            entry(vaporeon, 6)
        )

        val sorted = BinderSorting.sort(entries, BinderSort.LINEAGE, lineage)

        assertEquals(
            listOf("eevee", "vaporeon", "jolteon", "umbreon-ex", "pikachu", "sticker"),
            sorted.map { it.possession.card.id }
        )
    }

    @Test
    fun aSort_neverChangesTheSavedPositions() {
        val entries = listOf(entry(vaporeon, 1), entry(eevee, 2))

        val sorted = BinderSorting.sort(entries, BinderSort.NUMBER, lineage)

        assertEquals(listOf("eevee", "vaporeon"), sorted.map { it.possession.card.id })
        assertEquals(listOf(2, 1), sorted.map { it.position })
    }

    @Test
    fun coverage_countsCards_notPossessions() {
        val entries = listOf(
            entry(eevee, 1, Finish.NORMAL),
            entry(eevee, 2, Finish.HOLO),
            entry(vaporeon, 3),
            entry(pikachu, 4),
            entry(sticker, 5)
        )

        assertEquals(
            LineageCoverage(known = 2, total = 4),
            BinderSorting.coverage(entries, lineage)
        )
        assertEquals(LineageCoverage(0, 0), BinderSorting.coverage(emptyList(), lineage))
    }
}

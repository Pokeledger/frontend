package ca.cstjean.pokeledger.domain.binders

import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.Possession
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/** The temporary views of a binder: they order the cards, never the saved order. */
class BinderViewSortsTest {
    @Suppress("LongParameterList") // One argument per field the sorts read.
    private fun card(
        id: String,
        name: String,
        number: String,
        set: String?,
        rarity: String?,
        dex: List<Int>
    ) = CatalogCard(
        id = id,
        name = name,
        collectorNumber = number,
        setName = set,
        category = if (dex.isEmpty()) CardCategory.TRAINER else CardCategory.POKEMON,
        rarity = rarity,
        availableFinishes = Finish.entries,
        isLocal = set == null,
        pokedexNumbers = dex
    )

    private val eevee = card("e", "Eevee", "133/165", "151", "Common", listOf(133))
    private val mew = card("m", "Mew ex", "151/165", "151", "Double Rare", listOf(151))
    private val umbreon =
        card("u", "Umbreon", "060/131", "Prismatic Evolutions", "Rare", listOf(197))
    private val sticker = card("s", "Energy Sticker", "159/165", "151", "Mystery", emptyList())
    private val mine = card("p", "Abra", "1", null, null, listOf(63))

    private val entries = listOf(
        BinderEntry("1", Possession("p1", eevee, Finish.HOLO, 1), 0),
        BinderEntry("2", Possession("p2", mew, Finish.NORMAL, 1), 1),
        BinderEntry("3", Possession("p3", umbreon, Finish.REVERSE, 1), 2),
        BinderEntry("4", Possession("p4", sticker, Finish.NORMAL, 1), 3),
        BinderEntry("5", Possession("p5", mine, Finish.HOLO, 1), 4)
    )

    private fun order(sort: BinderSort) =
        BinderSorting.sort(entries.shuffled(Random(7)), sort, LineageIndex(emptyList()))
            .map { it.possession.card.name }

    @Test
    fun byName() {
        assertEquals(
            listOf("Abra", "Eevee", "Energy Sticker", "Mew ex", "Umbreon"),
            order(BinderSort.NAME)
        )
    }

    @Test
    fun byExtension_thenNumber_personalCardsLast() {
        assertEquals(
            listOf("Eevee", "Mew ex", "Energy Sticker", "Umbreon", "Abra"),
            order(BinderSort.SET)
        )
    }

    @Test
    fun byRarity_commonestFirst_unknownLast() {
        assertEquals(
            listOf("Eevee", "Umbreon", "Mew ex", "Energy Sticker", "Abra"),
            order(BinderSort.RARITY)
        )
    }

    @Test
    fun byFinish_thenNumber() {
        assertEquals(
            listOf("Mew ex", "Energy Sticker", "Abra", "Eevee", "Umbreon"),
            order(BinderSort.FINISH)
        )
    }

    @Test
    fun byPokedexNumber_cardsWithoutOneLast() {
        assertEquals(
            listOf("Abra", "Eevee", "Mew ex", "Umbreon", "Energy Sticker"),
            order(BinderSort.POKEDEX)
        )
        assertEquals(BinderSort.POKEDEX, BinderSort.fromApi("pokedex"))
    }
}

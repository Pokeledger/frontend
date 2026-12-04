package ca.cstjean.pokeledger.domain.catalog

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.domain.catalog.Finish.HOLO
import ca.cstjean.pokeledger.domain.catalog.Finish.NORMAL
import ca.cstjean.pokeledger.domain.catalog.Finish.REVERSE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P2A26E1-222: « Normale » is not offered when Core cannot know it and the card is printed holo only. */
class FinishAvailabilityTest {
    private val all = listOf(NORMAL, HOLO, REVERSE)

    @Test
    fun aHoloOnlyRarity_withTheThreeFinishes_losesNormal() {
        // Blastoise pl1-2 (Rare Holo), Hitmonchan pl1-129 (Rare Secret): Core sends the three finishes.
        assertEquals(listOf(HOLO, REVERSE), FinishAvailability.offered(all, "Rare Holo"))
        assertEquals(listOf(HOLO, REVERSE), FinishAvailability.offered(all, "Rare Secret"))
        assertEquals(
            listOf(HOLO, REVERSE),
            FinishAvailability.offered(emptyList(), "Special Illustration Rare")
        )
    }

    @Test
    fun aPlainOrUnknownRarity_keepsTheThreeFinishes() {
        for (rarity in listOf("Common", "Uncommon", "Rare", "Promo", "Pikachu Rare", null)) {
            assertEquals(rarity.toString(), all, FinishAvailability.offered(all, rarity))
        }
    }

    @Test
    fun finishesTheProviderListed_areKeptAsTheyAre() {
        // The provider said which finishes exist: a normal one it names is real, even for a holo rarity.
        assertEquals(
            listOf(NORMAL, HOLO),
            FinishAvailability.offered(listOf(NORMAL, HOLO), "Rare Holo")
        )
        assertEquals(listOf(HOLO), FinishAvailability.offered(listOf(HOLO), "Rare Holo V"))
    }

    @Test
    fun theResultIsNeverEmpty() {
        for (rarity in listOf("Rare Holo", "Rare Ultra", "Common", null)) {
            assertTrue(FinishAvailability.offered(emptyList(), rarity).isNotEmpty())
        }
    }

    @Test
    fun holoOnlyRarities_areReadAsTheProviderSpellsThem() {
        val holoOnly = listOf(
            "Rare Holo", "rare holo ex", "Rare Holo VMAX", "Holo Rare VSTAR", "Rare Secret",
            "Rare Rainbow", "Rare Ultra", "Ultra Rare", "Illustration Rare", "Hyper Rare",
            "Special illustration rare", "Double Rare", "Rare Shiny", "Shiny Ultra Rare",
            "Rare Shining", "Radiant Rare", "Amazing Rare", "ACE SPEC Rare", "Rare Prism Star",
            "Rare BREAK", "LEGEND", "Rare Prime", "Rare Holo LV.X", "Rare Holo GX",
            "Trainer Gallery Rare Holo"
        )
        holoOnly.forEach { assertTrue(it, FinishAvailability.isHoloOnly(it)) }
        listOf(
            "Common",
            "Uncommon",
            "Rare",
            "Promo",
            "Rare ACE",
            "Classic Collection",
            "Starter"
        ).forEach {
            assertFalse(it, FinishAvailability.isHoloOnly(it))
        }
    }

    @Test
    fun theCatalogMapper_appliesTheRule() {
        val blastoise = CatalogCardDto(
            id = "pl1-2",
            name = "Blastoise",
            rarity = "Rare Holo",
            availableFinishes = listOf("normal", "holo", "reverse")
        )
        assertEquals(listOf(HOLO, REVERSE), blastoise.toDomain().availableFinishes)
        assertEquals(all, blastoise.copy(rarity = "Rare").toDomain().availableFinishes)
    }
}

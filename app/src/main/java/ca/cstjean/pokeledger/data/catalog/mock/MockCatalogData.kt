package ca.cstjean.pokeledger.data.catalog.mock

import ca.cstjean.pokeledger.data.catalog.remote.CardCriteriaDto
import ca.cstjean.pokeledger.data.catalog.remote.CardSetDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.PokemonDto
import ca.cstjean.pokeledger.domain.catalog.sameCollectorNumber

/**
 * The one simulated catalog, shared by every mock (catalogue, inventory, goals). Identifiers follow the
 * opaque provider ids of `catalog.cards` (`sv3pt5-133`); names, numbers and rarities are illustrative and
 * prove nothing about the provider. The names and numbers of the Évoli mock-up are kept.
 * Searching for a scenario word, or adding one of the scenario cards, produces that failure.
 * The same scenario words work for the scan match (`POST /catalog/match`) on the recognized name.
 * Pikachu has more than ten variants, so the scan shows the "Plus…" button.
 *
 * No card has a picture (`imageSmall` is never set), on purpose: the client does not want fake card
 * pictures in the simulated data (P2A26E1-147). The screens show their neutral « Pas d'image » state.
 */
object MockCatalogData {
    const val OFFLINE = "offline"
    const val SERVER_ERROR = "servererror"
    const val TOO_MANY_REQUESTS = "toomany"
    const val UNAUTHORIZED = "unauthorized"

    /** A name the verification answers "unavailable" for. */
    const val UNAVAILABLE_NAME = "unavailable"

    const val SET_151 = "sv3pt5"
    const val SET_PRISMATIC = "sv8pt5"
    const val SET_SCARLET_VIOLET = "sv1"
    const val SET_PROMOS = "svp"
    const val SET_UNSUPPORTED = "unsupported"
    const val SET_EMPTY = "me1"

    /** Holds the failure scenarios only: never listed, never offered as an extension. */
    const val SET_SCENARIOS = "mock"

    const val CARD_OFFLINE = "mock-offline"
    const val CARD_SERVER_ERROR = "mock-servererror"
    const val CARD_TOO_MANY_REQUESTS = "mock-toomany"
    const val CARD_UNAUTHORIZED = "mock-unauthorized"

    // RM-CAT-05: a secret card is recognised by its rarity (configurable list, to be validated).
    val SECRET_RARITIES = setOf("Special Illustration Rare", "Hyper Rare", "Rare Secret")

    val sets: List<CardSetDto> = listOf(
        CardSetDto(SET_151, "151", printedTotal = 165, releaseDate = "2023-09-22"),
        CardSetDto(
            SET_PRISMATIC,
            "Prismatic Evolutions",
            printedTotal = 131,
            releaseDate = "2025-01-17"
        ),
        CardSetDto(
            SET_SCARLET_VIOLET,
            "Scarlet & Violet",
            printedTotal = 198,
            releaseDate = "2023-03-31"
        ),
        // No card imported, and the same date as Prismatic Evolutions: an empty extension, ties by name (O1.1).
        CardSetDto(SET_EMPTY, "Mega Evolution", printedTotal = 132, releaseDate = "2025-01-17"),
        CardSetDto(SET_PROMOS, "Black Star Promos"),
        CardSetDto(SET_UNSUPPORTED, "Unsupported Set", supported = false)
    )

    // The one family the simulated catalog gives lineage for; the other cards are honestly "unknown".
    private const val EEVEE = "Eevee"
    private const val PIKACHU_DEX = 25
    private const val PIKACHU_VARIANTS = 11

    private val all = listOf("normal", "holo", "reverse")
    private val noHolo = listOf("normal", "reverse")
    private val holoOnly = listOf("holo")

    @Suppress("LongParameterList") // One argument per field of a card.
    private fun card(
        set: String,
        number: String,
        name: String,
        rarity: String,
        pokedex: Int? = null,
        finishes: List<String> = all,
        supertype: String = "Pokémon",
        evolvesFrom: String? = null
    ): CatalogCardDto {
        val info = sets.first { it.id == set }
        return CatalogCardDto(
            id = "$set-${number.trimStart('0')}",
            name = name,
            setId = set,
            setName = info.name,
            number = number,
            printedTotal = info.printedTotal,
            rarity = rarity,
            supertype = supertype,
            nationalPokedexNumbers = listOfNotNull(pokedex),
            evolvesFrom = evolvesFrom,
            availableFinishes = finishes,
            isSecret = rarity in SECRET_RARITIES
        )
    }

    private fun scenario(id: String, name: String) = CatalogCardDto(
        id = id,
        name = name,
        setId = SET_SCENARIOS,
        setName = "Mock",
        number = "000",
        rarity = "Common",
        supertype = "Pokémon",
        availableFinishes = all
    )

    // Other printings of Pikachu (same name and Pokédex number), only for the scan match: they sit in the
    // scenario set, so they are not listed, and eleven more make the "Plus…" button appear.
    private val pikachuVariants: List<CatalogCardDto> = (1..PIKACHU_VARIANTS).map { index ->
        CatalogCardDto(
            id = "mock-pikachu-$index",
            name = "Pikachu",
            setId = SET_SCENARIOS,
            setName = "Mock",
            number = "%03d".format(index * 7),
            printedTotal = 100 + index * 9,
            rarity = if (index % 2 == 0) "Rare" else "Common",
            supertype = "Pokémon",
            nationalPokedexNumbers = listOf(PIKACHU_DEX),
            availableFinishes = all
        )
    }

    val cards: List<CatalogCardDto> = listOf(
        card(SET_151, "001", "Bulbasaur", "Common", 1),
        card(SET_151, "004", "Charmander", "Common", 4),
        card(SET_151, "007", "Squirtle", "Common", 7),
        card(SET_151, "025", "Pikachu", "Common", 25),
        card(SET_151, "133", "Eevee", "Common", 133),
        card(SET_151, "134", "Vaporeon", "Uncommon", 134, noHolo, evolvesFrom = EEVEE),
        card(SET_151, "135", "Jolteon", "Uncommon", 135, noHolo, evolvesFrom = EEVEE),
        card(SET_151, "136", "Flareon", "Uncommon", 136, noHolo, evolvesFrom = EEVEE),
        card(SET_151, "151", "Mew ex", "Double Rare", 151, holoOnly),
        card(
            SET_151,
            "159",
            "Energy Sticker",
            "Uncommon",
            finishes = noHolo,
            supertype = "Trainer"
        ),
        card(SET_151, "199", "Charizard ex", "Special Illustration Rare", 6, holoOnly),
        card(SET_PRISMATIC, "011", "Leafeon", "Rare", 470, evolvesFrom = EEVEE),
        card(SET_PRISMATIC, "026", "Glaceon", "Rare", 471, evolvesFrom = EEVEE),
        card(SET_PRISMATIC, "034", "Espeon", "Rare", 196, evolvesFrom = EEVEE),
        card(SET_PRISMATIC, "040", "Sylveon", "Rare", 700, evolvesFrom = EEVEE),
        card(SET_PRISMATIC, "060", "Umbreon", "Rare", 197, evolvesFrom = EEVEE),
        card(SET_PRISMATIC, "075", "Eevee ex", "Double Rare", 133, holoOnly),
        card(
            SET_PRISMATIC,
            "161",
            "Umbreon ex",
            "Special Illustration Rare",
            197,
            holoOnly,
            evolvesFrom = EEVEE
        ),
        card(
            SET_SCARLET_VIOLET,
            "189",
            "Professor's Research",
            "Uncommon",
            null,
            noHolo,
            "Trainer"
        ),
        CatalogCardDto(
            id = "sve-3",
            name = "Basic Water Energy",
            setId = SET_SCARLET_VIOLET,
            setName = "Scarlet & Violet",
            rarity = "Common",
            supertype = "Energy",
            availableFinishes = listOf("normal")
        ),
        card(SET_PROMOS, "173", "Eevee", "Promo", 133, holoOnly),
        card(SET_PROMOS, "174", "Glaceon", "Promo", 471, holoOnly, evolvesFrom = EEVEE),
        scenario(CARD_OFFLINE, "Offline Test Card"),
        scenario(CARD_SERVER_ERROR, "ServerError Test Card"),
        scenario(CARD_TOO_MANY_REQUESTS, "TooMany Test Card"),
        scenario(CARD_UNAUTHORIZED, "Unauthorized Test Card")
    ) + pikachuVariants

    /**
     * The Pokémon of the listed cards, for `GET /pokemon`: one per Pokédex number, named after its shortest
     * card name without the « ex » mark (« Eevee » for Eevee and Eevee ex).
     */
    val pokemon: List<PokemonDto> = cards
        .filter { it.setId != SET_SCENARIOS && it.nationalPokedexNumbers.size == 1 }
        .groupBy { it.nationalPokedexNumbers.single() }
        .map { (number, same) ->
            PokemonDto(number, same.map { it.name.removeSuffix(" ex") }.minBy { it.length })
        }
        .sortedBy { it.nationalPokedexNumber }

    fun find(id: String): CatalogCardDto? = cards.firstOrNull { it.id == id }

    fun CatalogCardDto.isSecret() = rarity in SECRET_RARITIES

    /** The catalog card of these criteria: same extension, same name and same printed number (O1.3 rules). */
    fun find(criteria: CardCriteriaDto): CatalogCardDto? = cards.firstOrNull {
        it.setId == criteria.setId && it.name.equals(criteria.name.trim(), ignoreCase = true) &&
            sameCollectorNumber(criteria.number, it.number)
    }
}

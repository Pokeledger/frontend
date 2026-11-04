package ca.cstjean.pokeledger.data.catalog.mock

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto

/**
 * Cards of the simulated catalog and the values that trigger a simulated failure (case-insensitive).
 * Searching for a scenario word, or adding one of the scenario cards, produces that failure.
 * The same scenario words work for the scan match (`POST /catalog/match`) on the recognized name.
 * Pikachu has more than ten variants, so the scan shows the "Plus…" button; no card has a picture.
 */
object MockCatalogData {
    const val OFFLINE = "offline"
    const val SERVER_ERROR = "servererror"
    const val TOO_MANY_REQUESTS = "toomany"
    const val UNAUTHORIZED = "unauthorized"

    /** A name the verification answers "unavailable" for. */
    const val UNAVAILABLE_NAME = "unavailable"

    const val CARD_OFFLINE = "mock-card-offline"
    const val CARD_SERVER_ERROR = "mock-card-servererror"
    const val CARD_TOO_MANY_REQUESTS = "mock-card-toomany"
    const val CARD_UNAUTHORIZED = "mock-card-unauthorized"

    private const val PIKACHU_DEX = 25
    private const val PIKACHU_VARIANTS = 11

    private val allFinishes = listOf("normal", "holo", "reverse")
    private val noHolo = listOf("normal", "reverse")

    // The identifier is the first word of the name: "Charizard ex" is mock-card-charizard.
    @Suppress("LongParameterList") // One card has this many printed facts.
    private fun pokemon(
        name: String,
        number: String,
        set: String,
        rarity: String,
        dex: Int,
        finishes: List<String> = allFinishes,
        id: String = "mock-card-${name.substringBefore(' ').lowercase()}"
    ) = CatalogCardDto(
        id = id,
        name = name,
        collectorNumber = number,
        setName = set,
        category = "pokemon",
        rarity = rarity,
        availableFinishes = finishes,
        pokedexNumber = dex
    )

    private fun scenario(id: String, name: String) = CatalogCardDto(
        id = id,
        name = name,
        collectorNumber = "000/000",
        setName = "Mock",
        category = "pokemon",
        rarity = "Common",
        availableFinishes = allFinishes
    )

    // Other printings of Pikachu: the same name and Pokédex number in other sets.
    private val pikachuVariants: List<CatalogCardDto> = (1..PIKACHU_VARIANTS).map { index ->
        pokemon(
            name = "Pikachu",
            number = "%03d/%03d".format(index * 7, 100 + index * 9),
            set = "Mock Set $index",
            rarity = if (index % 2 == 0) "Rare" else "Common",
            dex = PIKACHU_DEX,
            id = "mock-card-pikachu-$index"
        )
    }

    val cards: List<CatalogCardDto> = listOf(
        pokemon("Eevee", "133/165", "151", "Common", dex = 133),
        pokemon("Vaporeon", "134/165", "151", "Rare", dex = 134),
        pokemon("Jolteon", "135/165", "151", "Rare", dex = 135),
        pokemon("Flareon", "136/165", "151", "Rare", dex = 136),
        pokemon("Pikachu", "025/165", "151", "Common", dex = PIKACHU_DEX),
        pokemon("Leafeon", "011/131", "Prismatic Evolutions", "Rare", dex = 470),
        pokemon("Glaceon", "012/131", "Prismatic Evolutions", "Rare", dex = 471),
        pokemon(
            "Charizard ex",
            "199/165",
            "151",
            "Special Illustration Rare",
            dex = 6,
            finishes = listOf("holo")
        ),
        pokemon(
            "Espeon ex",
            "065/131",
            "Prismatic Evolutions",
            "Double Rare",
            dex = 196,
            finishes = listOf("holo")
        ),
        pokemon(
            "Umbreon ex",
            "060/131",
            "Prismatic Evolutions",
            "Double Rare",
            dex = 197,
            finishes = listOf("holo", "reverse")
        ),
        CatalogCardDto(
            id = "mock-card-research",
            name = "Professor's Research",
            collectorNumber = "189/165",
            setName = "151",
            category = "trainer",
            rarity = "Uncommon",
            availableFinishes = noHolo
        ),
        CatalogCardDto(
            id = "mock-card-fire-energy",
            name = "Basic Fire Energy",
            collectorNumber = "003/198",
            setName = "Scarlet & Violet",
            category = "energy",
            rarity = "Common",
            availableFinishes = noHolo
        ),
        scenario(CARD_OFFLINE, "Offline Test Card"),
        scenario(CARD_SERVER_ERROR, "ServerError Test Card"),
        scenario(CARD_TOO_MANY_REQUESTS, "TooMany Test Card"),
        scenario(CARD_UNAUTHORIZED, "Unauthorized Test Card")
    ) + pikachuVariants

    fun find(id: String): CatalogCardDto? = cards.firstOrNull { it.id == id }

    /** The verification id the simulated verification gives for [name]; the creation checks it. */
    fun verificationIdFor(name: String) = "mock-absent-${name.trim().lowercase()}"
}

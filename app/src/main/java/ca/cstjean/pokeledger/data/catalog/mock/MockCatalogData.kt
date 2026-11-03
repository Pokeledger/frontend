package ca.cstjean.pokeledger.data.catalog.mock

import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto

/**
 * Cards of the simulated catalog and the values that trigger a simulated failure (case-insensitive).
 * Searching for a scenario word, or adding one of the scenario cards, produces that failure.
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

    private val allFinishes = listOf("normal", "holo", "reverse")
    private val noHolo = listOf("normal", "reverse")

    // The identifier is the first word of the name: "Charizard ex" is mock-card-charizard.
    private fun pokemon(
        name: String,
        number: String,
        set: String,
        rarity: String,
        finishes: List<String> = allFinishes
    ) = CatalogCardDto(
        id = "mock-card-${name.substringBefore(' ').lowercase()}",
        name = name,
        collectorNumber = number,
        setName = set,
        category = "pokemon",
        rarity = rarity,
        availableFinishes = finishes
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

    val cards: List<CatalogCardDto> = listOf(
        pokemon("Eevee", "133/165", "151", "Common"),
        pokemon("Vaporeon", "134/165", "151", "Rare"),
        pokemon("Jolteon", "135/165", "151", "Rare"),
        pokemon("Flareon", "136/165", "151", "Rare"),
        pokemon("Pikachu", "025/165", "151", "Common"),
        pokemon("Leafeon", "011/131", "Prismatic Evolutions", "Rare"),
        pokemon("Glaceon", "012/131", "Prismatic Evolutions", "Rare"),
        pokemon(
            "Charizard ex",
            "199/165",
            "151",
            "Special Illustration Rare",
            listOf("holo")
        ),
        pokemon(
            "Espeon ex",
            "065/131",
            "Prismatic Evolutions",
            "Double Rare",
            listOf("holo")
        ),
        pokemon(
            "Umbreon ex",
            "060/131",
            "Prismatic Evolutions",
            "Double Rare",
            listOf("holo", "reverse")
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
    )

    fun find(id: String): CatalogCardDto? = cards.firstOrNull { it.id == id }

    /** The verification id the simulated verification gives for [name]; the creation checks it. */
    fun verificationIdFor(name: String) = "mock-absent-${name.trim().lowercase()}"
}

package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.catalog.remote.CardSetDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.FinishAvailability
import ca.cstjean.pokeledger.domain.catalog.knownRarity
import java.time.LocalDate

// Missing categories stay unknown; unknown finishes are ignored.
// Core v0.3.1 sends no printed total (P2A26E1-208, `printedTotal` null): the screens then add the one the app
// counts itself (domain/catalog/PrintedTotalRepository.kt). A total Core sends is shown as it is.
internal fun CatalogCardDto.toDomain(): CatalogCard {
    val finishes = availableFinishes.mapNotNull(Finish::fromApi).distinct()
    val printed = number?.takeIf { it.isNotBlank() }
    val total = printedTotal
    return CatalogCard(
        id = id,
        name = name,
        // "133" of a set of 165 is shown as printed on the card: "133/165".
        collectorNumber = if (printed != null && total != null && '/' !in printed) {
            "$printed/$total"
        } else {
            printed
        },
        setName = setName,
        category = CardCategory.fromApi(supertype) ?: CardCategory.UNKNOWN,
        rarity = knownRarity(rarity),
        // RM-INV-03: without price keys the provider names no finish, so the three are offered; a holo-only
        // rarity drops the unknown « Normale » (P2A26E1-222, FinishAvailability).
        availableFinishes = FinishAvailability.offered(finishes, rarity),
        isLocal = isLocal,
        setId = setId,
        pokedexNumbers = nationalPokedexNumbers,
        imageUrl = imageSmall?.takeIf { it.startsWith("https://") },
        evolvesFrom = evolvesFrom?.trim()?.ifEmpty { null },
        isSecret = isSecret
    )
}

// An unreadable date is unknown, never guessed.
internal fun CardSetDto.toDomain() = CardSet(
    id = id,
    name = name,
    supported = supported,
    releaseDate = releaseDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
)

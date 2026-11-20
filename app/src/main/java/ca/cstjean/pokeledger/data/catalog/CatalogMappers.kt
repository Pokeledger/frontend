package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.catalog.remote.CardSetDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import java.time.LocalDate

// Missing categories stay unknown; unknown finishes are ignored.
// Core v0.2.0 still sends the set total, secret cards included, as `printedTotal` on every card it returns
// (goals, offers, friends' binders, import...): with the real catalogue it is never shown. The simulated
// catalogue keeps real printed totals.
internal fun CatalogCardDto.toDomain(
    trustPrintedTotal: Boolean = BuildConfig.MOCK_CATALOG
): CatalogCard {
    val finishes = availableFinishes.mapNotNull(Finish::fromApi).distinct()
    val printed = number?.takeIf { it.isNotBlank() }
    val total = printedTotal.takeIf { trustPrintedTotal }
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
        rarity = rarity,
        // RM-INV-03: without price keys the provider names no finish, so the three are offered.
        availableFinishes = finishes.ifEmpty { Finish.entries },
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

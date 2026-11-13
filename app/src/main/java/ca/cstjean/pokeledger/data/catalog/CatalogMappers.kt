package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.catalog.remote.CardSetDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField

// Missing categories stay unknown; unknown finishes are ignored.
internal fun CatalogCardDto.toDomain(): CatalogCard {
    val finishes = availableFinishes.mapNotNull(Finish::fromApi).distinct()
    val printed = number?.takeIf { it.isNotBlank() }
    return CatalogCard(
        id = id,
        name = name,
        // "133" of a set of 165 is shown as printed on the card: "133/165".
        collectorNumber = if (printed != null && printedTotal != null && '/' !in printed) {
            "$printed/$printedTotal"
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
    releaseDate = releaseDate?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
)

/** First error of each personal-card field in a 400 answer; codes the app does not know are INVALID. */
internal fun ApiErrorDto.localCardErrors(): Map<LocalCardField, LocalCardError> = buildMap {
    errors.forEach { fieldError ->
        val field = when (fieldError.field) {
            "name" -> LocalCardField.NAME
            "collectorNumber", "number" -> LocalCardField.COLLECTOR_NUMBER
            "rarity" -> LocalCardField.RARITY
            else -> return@forEach
        }
        if (field !in this) {
            put(
                field,
                LocalCardError.entries.firstOrNull { it.name == fieldError.code }
                    ?: LocalCardError.INVALID
            )
        }
    }
}

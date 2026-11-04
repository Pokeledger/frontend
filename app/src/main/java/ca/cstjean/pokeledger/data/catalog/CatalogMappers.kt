package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.auth.remote.ApiErrorDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField

// An unknown category falls back to Pokémon, the most common one; unknown finishes are ignored.
internal fun CatalogCardDto.toDomain(): CatalogCard {
    val finishes = availableFinishes.mapNotNull(Finish::fromApi).distinct()
    return CatalogCard(
        id = id,
        name = name,
        collectorNumber = collectorNumber,
        setName = setName,
        category = CardCategory.fromApi(category) ?: CardCategory.POKEMON,
        rarity = rarity,
        // RM-INV-03: without price keys the provider names no finish, so the three are offered.
        availableFinishes = finishes.ifEmpty { Finish.entries },
        isLocal = isLocal,
        imageUrl = imageUrl?.takeIf { it.startsWith("https://") },
        pokedexNumber = pokedexNumber
    )
}

/** First error of each personal-card field in a 400 answer; codes the app does not know are INVALID. */
internal fun ApiErrorDto.localCardErrors(): Map<LocalCardField, LocalCardError> = buildMap {
    errors.forEach { fieldError ->
        val field = when (fieldError.field) {
            "name" -> LocalCardField.NAME
            "collectorNumber" -> LocalCardField.COLLECTOR_NUMBER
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

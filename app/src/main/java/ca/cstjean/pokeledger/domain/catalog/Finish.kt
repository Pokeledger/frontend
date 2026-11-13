package ca.cstjean.pokeledger.domain.catalog

/** Finish of a card. The values are the contract's (docs/api/inventory.md); there is no `promo`. */
enum class Finish(val apiValue: String) {
    NORMAL("normal"),
    HOLO("holo"),
    REVERSE("reverse");

    companion object {
        fun fromApi(value: String): Finish? = entries.firstOrNull { it.apiValue == value }
    }
}

/**
 * Category of a card. [apiValue] is the `supertype` of the backend catalog (`catalog.cards`), written as
 * the provider does: `Pokémon`, `Trainer`, `Energy`. Read without regard to case or accent.
 */
enum class CardCategory(val apiValue: String) {
    POKEMON("Pokémon"),
    TRAINER("Trainer"),
    ENERGY("Energy"),
    UNKNOWN("Unknown");

    companion object {
        fun fromApi(value: String?): CardCategory? {
            val key = value?.let(::normalize) ?: return null
            return entries.firstOrNull { normalize(it.apiValue) == key }
        }

        private fun normalize(value: String) = value.lowercase().replace('é', 'e')
    }
}

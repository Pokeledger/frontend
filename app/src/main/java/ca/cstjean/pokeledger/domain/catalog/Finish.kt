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

enum class CardCategory(val apiValue: String) {
    POKEMON("pokemon"),
    TRAINER("trainer"),
    ENERGY("energy");

    companion object {
        fun fromApi(value: String): CardCategory? = entries.firstOrNull { it.apiValue == value }
    }
}

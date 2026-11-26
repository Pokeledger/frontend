package ca.cstjean.pokeledger.domain.catalog

/**
 * A rarity as the provider names it, or null when it names none: blank, or the word « None » that some cards
 * (McDonald's collections, for one) carry instead of a rarity. Shown as an unknown rarity, never as « None ».
 */
fun knownRarity(raw: String?): String? =
    raw?.trim()?.takeUnless { it.isEmpty() || it.equals("none", ignoreCase = true) }

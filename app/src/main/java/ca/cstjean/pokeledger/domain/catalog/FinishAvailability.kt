package ca.cstjean.pokeledger.domain.catalog

/**
 * The finishes the app offers for a catalog card (P2A26E1-222).
 *
 * Core offers a finish unless the provider says it does not exist (`has_normal = null` counts as available,
 * RM-INV-03, point A18), and its answer cannot tell "unknown" from "exists". When all three finishes come back
 * for a card whose rarity is printed holo only (Rare Holo, secret, ultra, illustration rares…), the normal
 * finish is almost always an unknown one: on the production catalog (2026-12-04), 4 600 such cards have no
 * normal flag and 76 an explicit one (mostly EX era holo rares). A copy saved as « Normale » then never gets a
 * price, since prices are per finish. The app no longer offers « Normale » for those cards; holo and reverse stay.
 *
 * A card whose provider listed the finishes itself (fewer than three) is kept as it is, and a plain rarity
 * (Common, Uncommon, Rare, Promo…) or an unknown one keeps the three finishes. Copies already saved in
 * « Normale » stay in the inventory and can be changed to another finish.
 */
object FinishAvailability {
    // Holo-only rarities as the provider spells them, case ignored. « Rare » alone and « Promo » are not.
    private val HOLO_ONLY = Regex(
        "holo|secret|rainbow|ultra|illustration|hyper|shiny|shining|radiant|amazing|" +
            "double rare|ace spec|prism|break|legend|prime|lv\\.x|\\bstar\\b|\\bgx\\b|vmax|vstar",
        RegexOption.IGNORE_CASE
    )

    fun isHoloOnly(rarity: String?): Boolean = rarity != null && HOLO_ONLY.containsMatchIn(rarity)

    /** [finishes] as Core sent them (empty: the three); the result is never empty. */
    fun offered(finishes: List<Finish>, rarity: String?): List<Finish> {
        val all = finishes.ifEmpty { Finish.entries }
        val unknownNormal = all.containsAll(Finish.entries)
        return if (unknownNormal && isHoloOnly(rarity)) all - Finish.NORMAL else all
    }
}

package ca.cstjean.pokeledger.domain.catalog

import kotlinx.coroutines.flow.StateFlow

/**
 * The printed total of the extensions (the « 165 » of « 133/165 »), which Core does not give (v0.3.1,
 * P2A26E1-208). The app counts it itself, once per extension: the cards of the extension that are not
 * secret ([CatalogCard.isSecret]), less those of a shiny vault rarity ([SHINY_VAULT_RARITIES], numbered after
 * the printed total but not marked secret by the catalogue). Checked against the printed total of 20 real
 * extensions, from Base to Prismatic Evolutions. An extension of promos has no printed total.
 */
interface PrintedTotalRepository {
    /** The totals known so far, by extension id. An extension absent is not known (yet, or at all). */
    val totals: StateFlow<Map<String, Int>>

    /** Counts the printed total of [card]'s extension in the background, if it is wanted and not known yet. */
    fun request(card: CatalogCard)

    /** The totals known so far by extension name, for the screens that only get the name (history, value). */
    val totalsByName: StateFlow<Map<String, Int>>

    /**
     * Counts the printed total of the one extension named exactly [setName]. Two extensions with that name, or
     * none, give no total: the number stays alone rather than take another extension's total.
     */
    fun requestByName(setName: String)

    companion object {
        /** Rarities of the shiny vault cards, beyond the printed total of their extension (Paldean Fates). */
        val SHINY_VAULT_RARITIES = listOf("Shiny Rare", "Shiny Ultra Rare")
    }
}

/**
 * Whether [this] card's number needs a printed total: a catalog card of an extension (not a promo), whose number
 * is digits only and does not carry its total yet. `TG05`, `SV12` or `SWSH001` belong to sub-series whose total
 * is not counted, so they stay as they are.
 */
fun CatalogCard.wantsPrintedTotal(): Boolean =
    !isLocal && setId != null && wantsPrintedTotal(setName, collectorNumber)

/** The same rule from an extension name and a number only: digits, in an extension that is not of promos. */
fun wantsPrintedTotal(setName: String?, number: String?): Boolean =
    setName != null && number != null && number.isNotEmpty() && number.all(Char::isDigit) &&
        !setName.contains("promo", ignoreCase = true)

/** The number to show: « 133/165 » once the total of the extension is known, otherwise the number alone. */
fun CatalogCard.collectorNumberWith(totals: Map<String, Int>): String? {
    val total = setId?.let(totals::get)
    return if (total != null && wantsPrintedTotal()) "$collectorNumber/$total" else collectorNumber
}

/** « 51/64 » once the total of the extension named [setName] is known, otherwise [number] alone. */
fun printedNumberWith(setName: String?, number: String?, totalsByName: Map<String, Int>): String? {
    val total = setName?.let(totalsByName::get)
    return if (total != null && wantsPrintedTotal(setName, number)) "$number/$total" else number
}

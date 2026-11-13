package ca.cstjean.pokeledger.domain.catalog

/** What the user types to create a personal card (docs/api/inventory.md). */
data class LocalCardDraft(
    val name: String = "",
    val collectorNumber: String = "",
    val category: CardCategory = CardCategory.POKEMON,
    val rarity: String = "",
    val verificationSetId: String = ""
)

enum class LocalCardField { NAME, COLLECTOR_NUMBER, RARITY }

enum class LocalCardError { REQUIRED, TOO_LONG, INVALID }

object LocalCardRules {
    const val NAME_MAX = 100
    const val COLLECTOR_NUMBER_MAX = 20
    const val RARITY_MAX = 50

    /** First error of each invalid field; empty when the draft can be sent. */
    fun validate(draft: LocalCardDraft): Map<LocalCardField, LocalCardError> = buildMap {
        val name = draft.name.trim()
        if (name.isEmpty()) {
            put(LocalCardField.NAME, LocalCardError.REQUIRED)
        } else if (name.length > NAME_MAX) {
            put(LocalCardField.NAME, LocalCardError.TOO_LONG)
        }
        if (draft.collectorNumber.trim().length > COLLECTOR_NUMBER_MAX) {
            put(LocalCardField.COLLECTOR_NUMBER, LocalCardError.TOO_LONG)
        }
        if (draft.rarity.trim().length > RARITY_MAX) {
            put(LocalCardField.RARITY, LocalCardError.TOO_LONG)
        }
    }
}

package ca.cstjean.pokeledger.ui.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.QuantityError

/** The rarity as the provider writes it, translated when the app knows it. */
@Composable
fun rarityLabel(rarity: String): String = when (rarity.lowercase()) {
    "common" -> stringResource(R.string.rarity_common)
    "uncommon" -> stringResource(R.string.rarity_uncommon)
    "rare" -> stringResource(R.string.rarity_rare)
    "double rare" -> stringResource(R.string.rarity_double_rare)
    "illustration rare" -> stringResource(R.string.rarity_illustration_rare)
    "special illustration rare" -> stringResource(R.string.rarity_special_illustration_rare)
    "promo" -> stringResource(R.string.rarity_promo)
    CardQuery.SECRET -> stringResource(R.string.rarity_secret)
    else -> rarity
}

@StringRes
fun searchFieldLabel(field: SearchField): Int = when (field) {
    SearchField.NAME -> R.string.search_field_name
    SearchField.POKEDEX_NUMBER -> R.string.search_field_pokedex
    SearchField.COLLECTOR_NUMBER -> R.string.search_field_collection
}

@StringRes
fun searchFieldHint(field: SearchField): Int = when (field) {
    SearchField.NAME -> R.string.catalogue_search
    SearchField.POKEDEX_NUMBER -> R.string.search_hint_pokedex
    SearchField.COLLECTOR_NUMBER -> R.string.search_hint_collection
}

@Composable
fun searchErrorMessage(error: SearchInputError): String = when (error) {
    SearchInputError.NAME_TOO_LONG ->
        stringResource(R.string.search_error_name, CardQuery.MAX_NAME_LENGTH)

    SearchInputError.INVALID_POKEDEX_NUMBER ->
        stringResource(R.string.search_error_pokedex, CardQuery.MAX_POKEDEX_NUMBER)

    SearchInputError.INVALID_COLLECTOR_NUMBER ->
        stringResource(R.string.search_error_collection, CardQuery.MAX_COLLECTOR_NUMBER_LENGTH)
}

/** « 2 · Holo ×1, Normale ×1 »: the copies owned, then each finish (the detail of the mock-up). */
@Composable
fun ownedSummary(owned: OwnedCard): String {
    val finishes = owned.possessions.map {
        stringResource(
            R.string.owned_finish_count,
            stringResource(finishLabel(it.finish)),
            it.quantity
        )
    }.joinToString(", ")
    return stringResource(R.string.owned_summary, owned.total, finishes)
}

@StringRes
fun finishLabel(finish: Finish): Int = when (finish) {
    Finish.NORMAL -> R.string.finish_normal
    Finish.HOLO -> R.string.finish_holo
    Finish.REVERSE -> R.string.finish_reverse
}

@StringRes
fun categoryLabel(category: CardCategory): Int = when (category) {
    CardCategory.POKEMON -> R.string.category_pokemon
    CardCategory.TRAINER -> R.string.category_trainer
    CardCategory.ENERGY -> R.string.category_energy
    CardCategory.UNKNOWN -> R.string.category_unknown
}

@StringRes
fun requestFailureMessage(failure: RequestFailure): Int = when (failure) {
    RequestFailure.NETWORK -> R.string.request_error_network
    RequestFailure.SERVER -> R.string.request_error_server
    RequestFailure.TOO_MANY_REQUESTS -> R.string.request_error_too_many_requests
    RequestFailure.SESSION_EXPIRED -> R.string.request_error_session_expired
}

@StringRes
fun quantityErrorMessage(error: QuantityError): Int = when (error) {
    QuantityError.REQUIRED -> R.string.quantity_error_required
    QuantityError.NOT_INTEGER -> R.string.quantity_error_not_integer
    QuantityError.NOT_POSITIVE -> R.string.quantity_error_not_positive
    QuantityError.TOO_LARGE -> R.string.quantity_error_too_large
}

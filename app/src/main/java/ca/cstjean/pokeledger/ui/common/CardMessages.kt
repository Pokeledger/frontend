package ca.cstjean.pokeledger.ui.common

import androidx.annotation.StringRes
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.QuantityError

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

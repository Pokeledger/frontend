package ca.cstjean.pokeledger.ui.binders

import androidx.annotation.StringRes
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderNameError
import ca.cstjean.pokeledger.domain.binders.BinderSort
import ca.cstjean.pokeledger.ui.common.requestFailureMessage

@StringRes
fun nameErrorMessage(error: BinderNameError): Int = when (error) {
    BinderNameError.REQUIRED -> R.string.binders_name_required
    BinderNameError.TOO_LONG -> R.string.binders_name_too_long
}

@StringRes
fun noticeMessage(notice: BindersNotice): Int = when (notice) {
    BindersNotice.CREATED -> R.string.binders_notice_created
    BindersNotice.RENAMED -> R.string.binders_notice_renamed
    BindersNotice.DELETED -> R.string.binders_notice_deleted
    BindersNotice.CONFLICT -> R.string.binder_error_conflict
}

@StringRes
fun noticeMessage(notice: BinderNotice): Int = when (notice) {
    BinderNotice.ORDER_SAVED -> R.string.binder_notice_order_saved
    BinderNotice.REMOVED -> R.string.binder_notice_removed
    BinderNotice.CONFLICT -> R.string.binder_error_conflict
}

@StringRes
fun sortLabel(sort: BinderSort): Int = when (sort) {
    BinderSort.CUSTOM -> R.string.binder_sort_custom
    BinderSort.NUMBER -> R.string.binder_sort_number
    BinderSort.LINEAGE -> R.string.binder_sort_lineage
    BinderSort.NAME -> R.string.binder_sort_name
    BinderSort.SET -> R.string.binder_sort_set
    BinderSort.RARITY -> R.string.binder_sort_rarity
    BinderSort.FINISH -> R.string.binder_sort_finish
    BinderSort.POKEDEX -> R.string.binder_sort_pokedex
}

@StringRes
fun orderErrorMessage(error: OrderError): Int = when (error) {
    OrderError.PartiallySaved -> R.string.binder_order_partial
    OrderError.OutOfDate -> R.string.binder_order_out_of_date
    is OrderError.Request -> requestFailureMessage(error.failure)
}

@StringRes
fun placeErrorMessage(error: PlaceError): Int = when (error) {
    PlaceError.AlreadyIn -> R.string.card_binder_error_already_in
    PlaceError.PossessionGone -> R.string.card_binder_error_possession_gone
    PlaceError.BinderGone -> R.string.card_binder_error_binder_gone
    PlaceError.Conflict -> R.string.binder_error_conflict
    is PlaceError.Request -> requestFailureMessage(error.failure)
}

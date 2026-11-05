package ca.cstjean.pokeledger.ui.goals

import androidx.annotation.StringRes
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.NameError
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.domain.goals.SetError
import ca.cstjean.pokeledger.domain.goals.TargetError
import ca.cstjean.pokeledger.ui.common.quantityErrorMessage

@StringRes
fun priorityLabel(priority: Priority): Int = when (priority) {
    Priority.HIGH -> R.string.goal_priority_high
    Priority.MEDIUM -> R.string.goal_priority_medium
    Priority.LOW -> R.string.goal_priority_low
}

@StringRes
fun kindLabel(kind: GoalKind): Int = when (kind) {
    GoalKind.WISHLIST -> R.string.goal_kind_wishlist
    GoalKind.SET -> R.string.goal_kind_set
    GoalKind.CUSTOM -> R.string.goal_kind_custom
}

@StringRes
fun nameErrorMessage(error: NameError): Int = when (error) {
    NameError.REQUIRED -> R.string.goal_name_error_required
    NameError.TOO_LONG -> R.string.goal_name_error_too_long
}

@StringRes
fun setErrorMessage(error: SetError): Int = when (error) {
    SetError.REQUIRED -> R.string.goal_set_error_required
    SetError.NOT_FOUND -> R.string.goal_set_error_not_found
}

@StringRes
fun targetErrorMessage(error: TargetError): Int = when (error) {
    is TargetError.Quantity -> quantityErrorMessage(error.error)
    TargetError.InvalidPriority -> R.string.goal_target_error_invalid_priority
    TargetError.Duplicate -> R.string.goal_target_error_duplicate
    TargetError.CardNotFound -> R.string.goal_target_error_card_not_found
}

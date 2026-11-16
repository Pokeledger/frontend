package ca.cstjean.pokeledger.ui.more

/** Test tags of the More tab. */
object MoreTags {
    const val USERNAME = "more_username"
    const val ACCOUNT = "more_account"
    const val AVATAR = "more_avatar"
    const val ADMIN = "more_admin"
    const val SIGN_OUT = "more_sign_out"
    const val HISTORY = "more_history"
    const val PROFILE = "more_profile"
    const val FRIENDS = "more_friends"
    const val LANGUAGE = "more_language"
    const val STATISTICS = "more_statistics"
    const val THEME = "more_theme"
    const val VALUATION = "more_valuation"
}

/** What the entries of « Plus » open. */
data class MoreActions(
    val onSignOut: () -> Unit,
    val onOpenProfile: () -> Unit = {},
    val onOpenFriends: () -> Unit = {},
    val onOpenHistory: () -> Unit = {},
    val onOpenStatistics: () -> Unit = {},
    val onOpenValuation: () -> Unit = {},
    val onOpenTheme: () -> Unit = {}
)

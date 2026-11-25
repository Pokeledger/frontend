package ca.cstjean.pokeledger.ui.more

object MoreTags {
    const val USERNAME = "more_username"
    const val ACCOUNT = "more_account"
    const val AVATAR = "more_avatar"
    const val ADMIN = "more_admin"
    const val SIGN_OUT = "more_sign_out"
    const val DELETE_ACCOUNT = "more_delete_account"
    const val DELETE_ACCOUNT_PASSWORD = "more_delete_account_password"
    const val DELETE_ACCOUNT_CONFIRM = "more_delete_account_confirm"
    const val DELETE_ACCOUNT_PROBLEM = "more_delete_account_problem"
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
    val onOpenTheme: () -> Unit = {},
    /** The language chosen on the phone, kept on the account too. */
    val onLanguageChosen: (AppLanguage) -> Unit = {},
    val onDeleteAccount: () -> Unit = {}
)

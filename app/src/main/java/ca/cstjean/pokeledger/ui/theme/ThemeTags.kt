package ca.cstjean.pokeledger.ui.theme

/** Test tags of the theme chooser. */
object ThemeTags {
    const val BACK = "theme_back"
    const val LIGHT = "theme_mode_light"
    const val DARK = "theme_mode_dark"
    const val APPLY = "theme_apply"
    const val SAVE_FAILED = "theme_save_failed"

    fun option(theme: AppTheme) = "theme_option_${theme.key}"
}

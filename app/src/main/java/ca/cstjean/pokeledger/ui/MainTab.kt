package ca.cstjean.pokeledger.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import ca.cstjean.pokeledger.R

/** The six destinations of the bottom bar of the Évoli mock-up. */
enum class MainTab(@StringRes val label: Int, @DrawableRes val icon: Int) {
    COLLECTION(R.string.tab_collection, R.drawable.ic_nav_collection),
    CATALOGUE(R.string.tab_catalogue, R.drawable.ic_nav_catalogue),
    SCAN(R.string.tab_scan, R.drawable.ic_nav_scan),
    GOALS(R.string.tab_goals, R.drawable.ic_nav_goals),
    TRADES(R.string.tab_trades, R.drawable.ic_nav_trades),
    MORE(R.string.tab_more, R.drawable.ic_nav_more);

    val tag: String get() = "tab_${name.lowercase()}"
}

package ca.cstjean.pokeledger.ui.more

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi

/** The language of the app: the phone's, or French or English whatever the phone says. Kept on the account too. */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    FRENCH("fr"),
    ENGLISH("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag != null && it.tag == tag } ?: SYSTEM
    }
}

/**
 * Applies the language chosen in Plus › Langue on this phone (AccountPreferencesViewModel keeps it on the
 * account). From Android 13
 * the system keeps it (`LocaleManager`, also shown in the phone's per-app language settings); before, a private
 * preference is applied to the activity's context and the activity is recreated.
 */
object AppLanguages {
    private const val PREFERENCES = "pokeledger_language"
    private const val KEY = "language"

    fun current(context: Context): AppLanguage = if (Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.TIRAMISU
    ) {
        systemLanguage(context)
    } else {
        AppLanguage.fromTag(preferences(context).getString(KEY, null))
    }

    fun choose(activity: Activity, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The system recreates the activity in the new language.
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                language.tag?.let { LocaleList.forLanguageTags(it) }
                    ?: LocaleList.getEmptyLocaleList()
        } else {
            preferences(activity).edit().putString(KEY, language.tag).apply()
            activity.recreate()
        }
    }

    /** The context of the activity in the chosen language (Android 12 only; later the system does it). */
    fun wrap(base: Context): Context {
        val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            null
        } else {
            preferences(base).getString(KEY, null)
        }
        return tag?.let {
            val configuration = Configuration(base.resources.configuration)
            configuration.setLocales(LocaleList.forLanguageTags(it))
            base.createConfigurationContext(configuration)
        } ?: base
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun systemLanguage(context: Context): AppLanguage {
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        return if (locales.isEmpty) AppLanguage.SYSTEM else AppLanguage.fromTag(locales[0].language)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}

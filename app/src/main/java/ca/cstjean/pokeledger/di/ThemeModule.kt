package ca.cstjean.pokeledger.di

import android.content.Context
import ca.cstjean.pokeledger.data.theme.PreferencesThemeStore
import ca.cstjean.pokeledger.ui.theme.ThemeStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ThemeModule {
    @Provides
    @Singleton
    fun themeStore(@ApplicationContext context: Context): ThemeStore = PreferencesThemeStore(
        context.getSharedPreferences(PreferencesThemeStore.FILE_NAME, Context.MODE_PRIVATE)
    )
}

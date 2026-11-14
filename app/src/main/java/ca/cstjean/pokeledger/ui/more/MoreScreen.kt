package ca.cstjean.pokeledger.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** « Plus » account hub: profile, friends, history, statistics, valuation, language and sign-out. */
@Composable
@Suppress("LongMethod") // One block per entry of the hub.
fun MoreScreen(user: SessionUser, actions: MoreActions, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.more_title))
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(
                rememberScrollState()
            ).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.more_profile),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.home_greeting, user.username),
                modifier = Modifier.testTag(MoreTags.USERNAME)
            )
            if (user.role == UserRole.ADMIN) {
                Text(
                    text = stringResource(R.string.home_admin),
                    modifier = Modifier.testTag(MoreTags.ADMIN)
                )
            }
            OutlinedButton(
                onClick = actions.onOpenProfile,
                modifier = Modifier.fillMaxWidth().testTag(MoreTags.PROFILE)
            ) {
                Text(stringResource(R.string.more_edit_profile))
            }
            OutlinedButton(
                onClick = actions.onOpenFriends,
                modifier = Modifier.fillMaxWidth().testTag(MoreTags.FRIENDS)
            ) {
                Text(stringResource(R.string.more_friends))
            }
            if (!BuildConfig.MOCK_AUTH && BuildConfig.MOCK_PHOTOS) {
                Text(
                    stringResource(R.string.more_local_photos_notice),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            OutlinedButton(
                onClick = actions.onOpenHistory,
                modifier = Modifier.fillMaxWidth().testTag(MoreTags.HISTORY)
            ) {
                Text(stringResource(R.string.more_history))
            }
            OutlinedButton(
                onClick = actions.onOpenStatistics,
                modifier = Modifier.fillMaxWidth().testTag(MoreTags.STATISTICS)
            ) {
                Text(stringResource(R.string.more_statistics))
            }
            OutlinedButton(
                onClick = actions.onOpenValuation,
                modifier = Modifier.fillMaxWidth().testTag(MoreTags.VALUATION)
            ) {
                Text(stringResource(R.string.valuation_title))
            }
            LanguageChoice()
            OutlinedButton(
                onClick = actions.onSignOut,
                modifier = Modifier.fillMaxWidth().testTag(MoreTags.SIGN_OUT)
            ) {
                Text(stringResource(R.string.home_sign_out))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MoreScreenPreview() {
    PokeLedgerTheme {
        MoreScreen(SessionUser("1", "Ash_Ketchum", UserRole.ADMIN), MoreActions(onSignOut = {}))
    }
}

/** A4: Système, Français or English, kept on this phone only. */
@Composable
private fun LanguageChoice() {
    val activity = androidx.activity.compose.LocalActivity.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val current = androidx.compose.runtime.remember { AppLanguages.current(context) }
    Text(
        text = stringResource(R.string.more_language),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp)
    )
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppLanguage.entries.forEach { language ->
            androidx.compose.material3.FilterChip(
                selected = language == current,
                onClick = { activity?.let { AppLanguages.choose(it, language) } },
                label = { Text(stringResource(language.label())) },
                modifier = Modifier.testTag("${MoreTags.LANGUAGE}_${language.name.lowercase()}")
            )
        }
    }
}

private fun AppLanguage.label() = when (this) {
    AppLanguage.SYSTEM -> R.string.language_system
    AppLanguage.FRENCH -> R.string.language_french
    AppLanguage.ENGLISH -> R.string.language_english
}

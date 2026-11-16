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

/** « Plus » account hub: profile, history, collection valuation and sign-out. */
@Composable
@Suppress("LongParameterList") // Account identity and independent destinations of the hub.
fun MoreScreen(
    user: SessionUser,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenHistory: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenValuation: () -> Unit = {},
    onOpenTheme: () -> Unit = {}
) {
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
            MoreButton(
                onClick = onOpenProfile,
                tag = MoreTags.PROFILE,
                text = stringResource(R.string.more_edit_profile)
            )
            if (!BuildConfig.MOCK_AUTH && BuildConfig.MOCK_PHOTOS) {
                Text(
                    stringResource(R.string.more_local_photos_notice),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            MoreButton(
                onClick = onOpenHistory,
                tag = MoreTags.HISTORY,
                text = stringResource(R.string.more_history)
            )
            MoreButton(
                onClick = onOpenValuation,
                tag = MoreTags.VALUATION,
                text = stringResource(R.string.valuation_title)
            )
            MoreButton(
                onClick = onOpenTheme,
                tag = MoreTags.THEME,
                text = stringResource(R.string.more_theme)
            )
            MoreButton(
                onClick = onSignOut,
                tag = MoreTags.SIGN_OUT,
                text = stringResource(R.string.home_sign_out)
            )
        }
    }
}

@Composable
private fun MoreButton(onClick: () -> Unit, tag: String, text: String) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Text(text)
    }
}

@Preview(showBackground = true)
@Composable
private fun MoreScreenPreview() {
    PokeLedgerTheme { MoreScreen(SessionUser("1", "Ash_Ketchum", UserRole.ADMIN), onSignOut = {}) }
}

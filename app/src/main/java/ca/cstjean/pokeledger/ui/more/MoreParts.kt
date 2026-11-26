package ca.cstjean.pokeledger.ui.more

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

@Composable
internal fun AdminBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Text(
            text = stringResource(R.string.home_admin),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 2.dp)
                .testTag(MoreTags.ADMIN)
        )
    }
}

/** Système, Français or English, kept on this phone and, through [onChosen], on the account. */
@Composable
internal fun LanguageChoice(onChosen: (AppLanguage) -> Unit = {}) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val current = remember { AppLanguages.current(context) }
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            IconBadge(R.drawable.ic_more_language)
            Text(
                stringResource(R.string.more_language),
                style = MaterialTheme.typography.titleMedium
            )
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AppLanguage.entries.forEachIndexed { index, language ->
                SegmentedButton(
                    selected = language == current,
                    onClick = {
                        activity?.let {
                            onChosen(language)
                            AppLanguages.choose(it, language)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, AppLanguage.entries.size),
                    modifier = Modifier.testTag("${MoreTags.LANGUAGE}_${language.name.lowercase()}")
                ) {
                    Text(stringResource(language.label()), maxLines = 1)
                }
            }
        }
    }
}

/** Under « Se déconnecter », plain text in the error colour; the dialog asks for the password before anything. */
@Composable
internal fun DeleteAccountEntry(onDeleteAccount: () -> Unit) {
    TextButton(
        onClick = onDeleteAccount,
        modifier = Modifier.fillMaxWidth().testTag(MoreTags.DELETE_ACCOUNT)
    ) {
        Text(
            stringResource(R.string.delete_account_entry),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/** Apart from the rest, outlined in the error colour: leaving is never a mis-tap on a neighbouring entry. */
@Composable
internal fun SignOut(onSignOut: () -> Unit) {
    Surface(
        onClick = onSignOut,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.error,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .testTag(MoreTags.SIGN_OUT)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(R.drawable.ic_more_sign_out),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                stringResource(R.string.home_sign_out),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

internal fun AppLanguage.label() = when (this) {
    AppLanguage.SYSTEM -> R.string.language_system
    AppLanguage.FRENCH -> R.string.language_french
    AppLanguage.ENGLISH -> R.string.language_english
}

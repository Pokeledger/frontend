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
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.ui.common.ProfileAvatar
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/**
 * « Plus »: the account card on top, then grouped entries (Compte, Collection, Préférences) drawn as the panels of
 * the Évoli mock-up, each with its icon, a short explanation and a chevron; « Se déconnecter » last, apart.
 */
@Composable
fun MoreScreen(
    user: SessionUser,
    actions: MoreActions,
    modifier: Modifier = Modifier,
    account: OwnProfile? = null
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.more_title))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AccountCard(user, account, actions.onOpenProfile)
            AccountSection(actions)
            CollectionSection(actions)
            if (!BuildConfig.MOCK_AUTH && BuildConfig.MOCK_PHOTOS) {
                Text(
                    stringResource(R.string.more_local_photos_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
            Section(R.string.more_section_preferences) {
                LanguageChoice(actions.onLanguageChosen)
                RowDivider()
                MoreRow(
                    icon = R.drawable.ic_more_theme,
                    title = stringResource(R.string.more_theme),
                    subtitle = stringResource(R.string.more_theme_hint),
                    tag = MoreTags.THEME,
                    onClick = actions.onOpenTheme
                )
            }
            SignOut(actions.onSignOut)
            DeleteAccountEntry(actions.onDeleteAccount)
        }
    }
}

@Composable
private fun AccountSection(actions: MoreActions) = Section(R.string.more_section_account) {
    MoreRow(
        icon = R.drawable.ic_more_profile,
        title = stringResource(R.string.profile_title),
        subtitle = stringResource(R.string.more_profile_hint),
        tag = MoreTags.PROFILE,
        onClick = actions.onOpenProfile
    )
    RowDivider()
    MoreRow(
        icon = R.drawable.ic_more_friends,
        title = stringResource(R.string.more_friends),
        subtitle = stringResource(R.string.more_friends_hint),
        tag = MoreTags.FRIENDS,
        onClick = actions.onOpenFriends
    )
}

@Composable
private fun CollectionSection(actions: MoreActions) = Section(R.string.more_section_collection) {
    MoreRow(
        icon = R.drawable.ic_more_history,
        title = stringResource(R.string.more_history),
        subtitle = stringResource(R.string.more_history_hint),
        tag = MoreTags.HISTORY,
        onClick = actions.onOpenHistory
    )
    RowDivider()
    MoreRow(
        icon = R.drawable.ic_more_statistics,
        title = stringResource(R.string.more_statistics),
        subtitle = stringResource(R.string.more_statistics_hint),
        tag = MoreTags.STATISTICS,
        onClick = actions.onOpenStatistics
    )
    RowDivider()
    MoreRow(
        icon = R.drawable.ic_more_valuation,
        title = stringResource(R.string.valuation_title),
        subtitle = stringResource(R.string.more_valuation_hint),
        tag = MoreTags.VALUATION,
        onClick = actions.onOpenValuation
    )
}

/**
 * The account: the profile photo (or the initial), the display name, « @pseudo » and the administrator mark.
 * Touching it opens the profile, where the photo is changed.
 */
@Composable
private fun AccountCard(user: SessionUser, account: OwnProfile?, onOpenProfile: () -> Unit) {
    val name = account?.displayName ?: user.username
    Surface(
        onClick = onOpenProfile,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag(MoreTags.ACCOUNT)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ProfileAvatar(
                name = name,
                url = account?.avatarUrl,
                size = 64.dp,
                modifier = Modifier.testTag(MoreTags.AVATAR)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_greeting, name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(MoreTags.USERNAME)
                )
                Text(
                    text = "@${user.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (user.role == UserRole.ADMIN) AdminBadge()
            }
            Chevron()
        }
    }
}

/** A titled group of entries, in one rounded panel. */
@Composable
private fun Section(@StringRes title: Int, content: @Composable () -> Unit) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier
            .padding(start = 8.dp, top = 12.dp)
            .semantics { heading() }
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column { content() }
    }
}

/** One entry: icon in its round badge, title, explanation, chevron. [onClick] null shows it, not offered yet. */
@Composable
private fun MoreRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    tag: String,
    onClick: (() -> Unit)?
) {
    val enabled = onClick != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick ?: {})
            .testTag(tag)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        IconBadge(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (enabled) Chevron()
    }
}

@Composable
internal fun IconBadge(@DrawableRes icon: Int) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun Chevron() {
    Text(
        "›",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.padding(start = 72.dp)
    )
}

private const val DISABLED_ALPHA = 0.45f

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun MoreScreenPreview() {
    PokeLedgerTheme {
        MoreScreen(SessionUser("1", "Ash_Ketchum", UserRole.ADMIN), MoreActions(onSignOut = {}))
    }
}

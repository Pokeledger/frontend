package ca.cstjean.pokeledger.ui.trades

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.profile.Person
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.profile.SharedBinderSummary
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.HintText
import ca.cstjean.pokeledger.ui.common.LinkButton
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ProfileAvatar
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SearchPill
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.StatusChip
import ca.cstjean.pokeledger.ui.profile.AvatarEditor
import ca.cstjean.pokeledger.ui.profile.ProfileRoute
import ca.cstjean.pokeledger.ui.profile.ProfileViewModel

/** Social sections retain their selection while a trade or profile is open. */
@Composable
fun SocialHome(
    session: String,
    onOpenProfile: (String) -> Unit,
    section: Int,
    onSection: (Int) -> Unit,
    exchanges: @Composable () -> Unit
) {
    var ownProfile by rememberSaveable(session) { mutableStateOf(false) }
    BackHandler(ownProfile) { ownProfile = false }
    if (ownProfile) {
        ProfileRoute(
            hiltViewModel<ProfileViewModel>(key = "social-own-$session"),
            onBack = { ownProfile = false },
            avatar = { p, enabled, saved ->
                AvatarEditor(p, enabled, saved)
            }
        )
        return
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(stringResource(R.string.social_title), action = {
            SecondaryPill(onClick = { ownProfile = true }) {
                Text(stringResource(R.string.profile_title))
            }
        })
        SocialSections(section, onSection)
        if (BuildConfig.MOCK_PROFILE) {
            HintText(
                stringResource(R.string.social_demo),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }
        when (section) {
            0 -> exchanges()

            1 -> FriendsRoute(hiltViewModel(key = "social-friends-$session"), {
                onSection(0)
            }, onOpenProfile, embedded = true)

            else -> PeopleScreen(hiltViewModel(key = "social-search-$session"), onOpenProfile)
        }
    }
}

/** Échanges, Amis, Rechercher: one segmented row, the chosen one filled with the field colour. */
@Composable
private fun SocialSections(section: Int, onSection: (Int) -> Unit) {
    val labels = listOf(R.string.trades_title, R.string.friends_title, R.string.social_search)
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        activeBorderColor = MaterialTheme.colorScheme.secondary,
        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        inactiveContentColor = MaterialTheme.colorScheme.onSurface,
        inactiveBorderColor = MaterialTheme.colorScheme.secondary
    )
    SingleChoiceSegmentedButtonRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 4.dp)
    ) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = section == index,
                onClick = { onSection(index) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                colors = colors,
                modifier = Modifier.testTag("social_section_$index")
            ) {
                Text(
                    stringResource(label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (section == index) FontWeight.Bold else null
                )
            }
        }
    }
}

/** Photo, display name and « @pseudo »: the same line everywhere a person is listed. */
@Composable
fun ProfileIdentity(profile: PublicProfile, modifier: Modifier = Modifier, avatarSize: Dp = 48.dp) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ProfileAvatar(profile.displayName, profile.avatarUrl, size = avatarSize)
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                profile.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "@${profile.username}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** A person in a list: their own rounded card, the identity on top and the actions under it. */
@Composable
internal fun PersonCard(
    profile: PublicProfile,
    modifier: Modifier = Modifier,
    note: String? = null,
    actions: @Composable () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProfileIdentity(profile)
            note?.let { HintText(it) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) { actions() }
        }
    }
}

@Composable
internal fun PeopleScreen(viewModel: PeopleViewModel, onOpen: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SearchPill(
            value = state.query,
            onValueChange = viewModel::query,
            placeholder = stringResource(R.string.social_search_hint),
            tag = "social_search_field"
        )
        if (state.query.isBlank() && state.people.isEmpty()) {
            HintText(
                stringResource(R.string.social_search_explanation),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        state.people.forEach { person ->
            PersonRow(person, state.sending, onOpen) { viewModel.send(person) }
        }
        if (state.loading) LoadingLine(stringResource(R.string.trades_loading), "social_loading")
        val nothingFound = state.query.isNotBlank() && state.people.isEmpty()
        if (!state.loading && !state.failed && nothingFound) {
            HintText(stringResource(R.string.social_no_results), center = true)
        }
        ProblemBanner(state.sendProblem)
        if (state.failed) ErrorBanner(stringResource(R.string.social_error))
        if (state.failed || state.people.size < state.total) {
            SecondaryPill(
                onClick = viewModel::more,
                enabled = !state.loading,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.social_more)) }
        }
    }
}

@Composable
private fun PersonRow(
    person: Person,
    sending: Boolean,
    onOpen: (String) -> Unit,
    onSend: () -> Unit
) {
    PersonCard(
        person.profile,
        note = if (person.canView) null else stringResource(R.string.social_private)
    ) {
        if (person.canView) {
            LinkButton(
                stringResource(R.string.trade_open_profile),
                onClick = { onOpen(person.profile.id) }
            )
        }
        RelationshipAction(person.relationship, sending, onSend)
    }
}

/** « Ajouter en ami » while nothing links the two accounts; otherwise the state of the link, as a label. */
@Composable
internal fun RelationshipAction(
    relationship: String,
    busy: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (relationship == "none") {
        PrimaryPill(onClick = onAdd, enabled = !busy, modifier = modifier) {
            Text(stringResource(R.string.friends_add))
        }
    } else {
        StatusChip(
            stringResource(
                when (relationship) {
                    "friend" -> R.string.social_friend
                    "incoming" -> R.string.social_received
                    else -> R.string.friends_request_sent
                }
            ),
            modifier = modifier
        )
    }
}

@Composable
fun SharedBinders(
    profile: PublicProfile,
    viewModel: SharedBindersViewModel = hiltViewModel(key = "shared-${profile.id}")
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(profile.id) { viewModel.open(profile.id) }
    BackHandler(state.selected != null) { viewModel.select(null) }
    val selected = state.selected
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selected == null) {
            Text(
                stringResource(R.string.social_binders),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
            state.binders.forEach { binder -> BinderRow(binder) { viewModel.select(binder) } }
        } else {
            LinkButton(
                stringResource(R.string.social_all_binders),
                onClick = { viewModel.select(null) }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    selected.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusChip(stringResource(R.string.social_read_only))
            }
            SharedCards(state)
        }
        when {
            state.unavailable -> ErrorBanner(stringResource(R.string.public_profile_missing))
            state.loading -> LoadingLine(stringResource(R.string.trades_loading), "shared_loading")
            state.failed -> ErrorBanner(stringResource(R.string.social_error))
            state.total == 0 -> HintText(stringResource(R.string.social_empty_binders))
        }
        val count = if (selected == null) state.binders.size else state.entries.size
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
        ) {
            if (!state.unavailable && (state.failed || count < state.total)) {
                LinkButton(
                    stringResource(R.string.social_more),
                    onClick = viewModel::more,
                    enabled = !state.loading
                )
            }
            LinkButton(
                stringResource(R.string.social_refresh),
                onClick = { viewModel.select(state.selected) },
                enabled = !state.loading
            )
        }
    }
}

@Composable
private fun BinderRow(binder: SharedBinderSummary, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().testTag("shared_binder_${binder.id}")
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    binder.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                HintText(
                    pluralStringResource(
                        R.plurals.social_binder_cards,
                        binder.cardCount,
                        binder.cardCount
                    )
                )
            }
            Text(
                "›",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SharedCards(state: SharedBindersState) {
    state.entries.chunked(GRID_COLUMNS).forEach { entries ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { entry ->
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CardImage(
                        entry.card.imageUrl,
                        entry.card.name,
                        finish = Finish.fromApi(entry.finish),
                        photoUrl = entry.photoUrl
                    )
                    Text(
                        entry.card.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Finish.fromApi(entry.finish)?.let { FinishBadge(it, compact = true) }
                }
            }
            repeat(GRID_COLUMNS - entries.size) { Column(Modifier.weight(1f)) {} }
        }
    }
}

private const val GRID_COLUMNS = 3

package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.ui.common.ErrorBanner
import ca.cstjean.pokeledger.ui.common.HintText
import ca.cstjean.pokeledger.ui.common.LinkButton
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ProfileAvatar
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.SectionPanel
import ca.cstjean.pokeledger.ui.common.StatusChip
import ca.cstjean.pokeledger.ui.common.readableFieldColors

/** Plus › Amis (N3.3–N3.4). */
@Composable
fun FriendsRoute(
    viewModel: FriendsViewModel,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    embedded: Boolean = false
) {
    LaunchedEffect(viewModel) { viewModel.open() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(
            rememberScrollState()
        ).padding(bottom = 16.dp)
    ) {
        if (!embedded) ScreenTitle(stringResource(R.string.friends_title), onBack = onBack)
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!embedded) AddByIdentifier(state, viewModel) else ProblemBanner(state.problem)
            Heading(R.string.friends_incoming)
            RequestList(state.incoming, incoming = true, viewModel)
            Heading(R.string.friends_list)
            HintText(stringResource(R.string.friends_no_contact))
            FriendList(state, viewModel, onOpenProfile)
            Heading(R.string.friends_outgoing)
            RequestList(state.outgoing, incoming = false, viewModel)
        }
    }
    state.confirmRemove?.let { friend ->
        TradeConfirm(
            title = stringResource(R.string.friends_remove_title),
            text = stringResource(R.string.friends_remove_text, friend.username),
            confirm = stringResource(R.string.friends_remove),
            onConfirm = { viewModel.remove(friend) },
            onDismiss = { viewModel.askRemove(null) }
        )
    }
}

@Composable
private fun AddByIdentifier(state: FriendsUiState, viewModel: FriendsViewModel) {
    SectionPanel(stringResource(R.string.friends_add_heading)) {
        HintText(stringResource(R.string.friends_add_explanation))
        OutlinedTextField(
            value = state.recipientId,
            onValueChange = viewModel::changeRecipient,
            label = { Text(stringResource(R.string.profile_id)) },
            singleLine = true,
            colors = readableFieldColors(),
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().testTag(TradeTags.RECIPIENT)
        )
        PrimaryPill(
            onClick = viewModel::send,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().testTag(TradeTags.SEND)
        ) {
            Text(stringResource(R.string.friends_send))
        }
        ProblemBanner(state.problem)
        state.outcome?.let {
            StatusChip(
                stringResource(
                    when (it) {
                        FriendOutcome.SENT -> R.string.friends_request_sent
                        FriendOutcome.ACCEPTED -> R.string.friends_accepted_done
                        FriendOutcome.REJECTED -> R.string.friends_rejected_done
                        FriendOutcome.REMOVED -> R.string.friends_removed_done
                    }
                )
            )
        }
    }
}

@Composable
private fun RequestList(
    list: TradeList<ca.cstjean.pokeledger.domain.trades.FriendRequest>,
    incoming: Boolean,
    viewModel: FriendsViewModel
) {
    when {
        !list.isLoaded && list.isLoading -> LoadingLine(
            stringResource(R.string.trades_loading),
            "friends_loading"
        )

        list.isLoaded && list.items.isEmpty() -> EmptyLine(
            stringResource(
                if (incoming) R.string.friends_incoming_empty else R.string.friends_outgoing_empty
            )
        )

        else -> list.items.forEach { request ->
            val other = if (incoming) request.sender else request.recipient
            PersonCard(other) {
                if (incoming) {
                    SecondaryPill(
                        onClick = { viewModel.reject(request) },
                        modifier = Modifier.testTag("friends_reject_${request.id}")
                    ) { Text(stringResource(R.string.friends_reject)) }
                    PrimaryPill(
                        onClick = { viewModel.accept(request) },
                        modifier = Modifier.testTag("friends_accept_${request.id}")
                    ) { Text(stringResource(R.string.friends_accept)) }
                } else {
                    StatusChip(stringResource(R.string.friends_pending))
                }
            }
        }
    }
    ListFooter(list, {
        viewModel.moreRequests(if (incoming) Direction.INCOMING else Direction.OUTGOING)
    }, "friends_more")
}

@Composable
private fun FriendList(
    state: FriendsUiState,
    viewModel: FriendsViewModel,
    onOpenProfile: (String) -> Unit
) {
    val list = state.friends
    when {
        !list.isLoaded && list.isLoading -> LoadingLine(
            stringResource(R.string.trades_loading),
            "friends_loading"
        )

        list.isLoaded && list.items.isEmpty() -> EmptyLine(stringResource(R.string.friends_empty))

        else -> list.items.forEach { friend ->
            PersonCard(friend) {
                LinkButton(
                    stringResource(R.string.friends_remove),
                    onClick = { viewModel.askRemove(friend) },
                    modifier = Modifier.testTag("friends_remove_${friend.id}")
                )
                SecondaryPill(onClick = { onOpenProfile(friend.id) }) {
                    Text(stringResource(R.string.trade_open_profile))
                }
            }
        }
    }
    ListFooter(list, viewModel::moreFriends, "friends_more_friends")
}

/** An empty list: a quiet line in a panel, so the section still reads as one block. */
@Composable
private fun EmptyLine(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        HintText(text, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun Heading(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 8.dp, top = 12.dp).semantics { heading() }
    )
}

/** Someone else's profile (N3.2): photo, names, the friendship and then the binders they share. */
@Composable
fun PublicProfileRoute(
    viewModel: PublicProfileViewModel,
    onBack: () -> Unit,
    binders: @Composable (PublicProfile) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(
            rememberScrollState()
        ).padding(bottom = 16.dp)
    ) {
        ScreenTitle(stringResource(R.string.public_profile_title), onBack = onBack)
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val profile = state.profile
            when {
                profile != null -> {
                    PublicHeader(profile, state, viewModel::addFriend) {
                        viewModel.checkRelationship()
                    }
                    ProblemBanner(state.problem)
                    binders(profile)
                }

                state.isLoading -> LoadingLine(
                    stringResource(R.string.trades_loading),
                    "public_profile_loading"
                )

                state.missing -> ErrorBanner(
                    stringResource(R.string.public_profile_missing),
                    modifier = Modifier.testTag("public_profile_missing")
                )

                else -> ProblemBanner(state.loadProblem)
            }
        }
    }
}

@Composable
private fun PublicHeader(
    profile: PublicProfile,
    state: PublicProfileUiState,
    onAdd: () -> Unit,
    onCheck: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(20.dp).testTag("public_profile_username"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProfileAvatar(profile.displayName, profile.avatarUrl, size = 96.dp)
            Text(
                profile.displayName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                "@${profile.username}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val relationship = if (state.requestSent) "outgoing" else state.relationship
            if (state.checkingRelationship && !state.requestSent) {
                HintText(
                    stringResource(R.string.social_relationship_checking),
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else if (relationship == null) {
                UnknownRelationship(onCheck)
            } else {
                RelationshipAction(
                    relationship,
                    busy = state.busy,
                    onAdd = onAdd,
                    modifier = Modifier.padding(top = 8.dp).testTag(TradeTags.ADD_FRIEND)
                )
            }
            HintText(
                stringResource(R.string.public_profile_no_contact),
                center = true,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/** The link could not be read: say so and offer to check again, never a guess. */
@Composable
private fun UnknownRelationship(onCheck: () -> Unit) {
    HintText(
        stringResource(R.string.social_relationship_unknown),
        center = true,
        modifier = Modifier.padding(top = 8.dp)
    )
    LinkButton(stringResource(R.string.action_retry), onClick = onCheck)
}

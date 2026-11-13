package ca.cstjean.pokeledger.ui.trades

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.trades.Direction
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.ScreenTitle

/** Plus › Amis (N3.3–N3.4). */
@Composable
fun FriendsRoute(viewModel: FriendsViewModel, onBack: () -> Unit, onOpenProfile: (String) -> Unit) {
    LaunchedEffect(viewModel) { viewModel.open() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(
            rememberScrollState()
        ).padding(bottom = 16.dp)
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.profile_back)) }
        ScreenTitle(stringResource(R.string.friends_title))
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AddByIdentifier(state, viewModel)
            Heading(R.string.friends_incoming)
            RequestList(state.incoming, incoming = true, viewModel)
            Heading(R.string.friends_list)
            Text(
                stringResource(R.string.friends_no_contact),
                style = MaterialTheme.typography.bodySmall
            )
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
    Heading(R.string.friends_add_heading)
    Text(
        stringResource(R.string.friends_add_explanation),
        style = MaterialTheme.typography.bodySmall
    )
    OutlinedTextField(
        value = state.recipientId,
        onValueChange = viewModel::changeRecipient,
        label = { Text(stringResource(R.string.profile_id)) },
        singleLine = true,
        enabled = !state.busy,
        modifier = Modifier.fillMaxWidth().testTag(TradeTags.RECIPIENT)
    )
    Button(
        onClick = viewModel::send,
        enabled = !state.busy,
        modifier = Modifier.testTag(TradeTags.SEND)
    ) {
        Text(stringResource(R.string.friends_send))
    }
    ProblemBanner(state.problem)
    state.outcome?.let {
        Text(
            stringResource(
                when (it) {
                    FriendOutcome.SENT -> R.string.friends_request_sent
                    FriendOutcome.ACCEPTED -> R.string.friends_accepted_done
                    FriendOutcome.REJECTED -> R.string.friends_rejected_done
                    FriendOutcome.REMOVED -> R.string.friends_removed_done
                }
            ),
            color = MaterialTheme.colorScheme.primary
        )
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

        list.isLoaded && list.items.isEmpty() -> Text(
            stringResource(
                if (incoming) R.string.friends_incoming_empty else R.string.friends_outgoing_empty
            )
        )

        else -> list.items.forEach { request ->
            val other = if (incoming) request.sender else request.recipient
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(profileLine(other), modifier = Modifier.weight(1f))
                if (incoming) {
                    TextButton(
                        onClick = { viewModel.accept(request) },
                        modifier = Modifier.testTag("friends_accept_${request.id}")
                    ) { Text(stringResource(R.string.friends_accept)) }
                    TextButton(
                        onClick = { viewModel.reject(request) },
                        modifier = Modifier.testTag("friends_reject_${request.id}")
                    ) { Text(stringResource(R.string.friends_reject)) }
                } else {
                    Text(
                        stringResource(R.string.friends_pending),
                        style = MaterialTheme.typography.labelMedium
                    )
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

        list.isLoaded && list.items.isEmpty() -> Text(stringResource(R.string.friends_empty))

        else -> list.items.forEach { friend ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(profileLine(friend), modifier = Modifier.weight(1f))
                TextButton(onClick = { onOpenProfile(friend.id) }) {
                    Text(stringResource(R.string.trade_open_profile))
                }
                OutlinedButton(
                    onClick = { viewModel.askRemove(friend) },
                    modifier = Modifier.testTag("friends_remove_${friend.id}")
                ) { Text(stringResource(R.string.friends_remove)) }
            }
        }
    }
    ListFooter(list, viewModel::moreFriends, "friends_more_friends")
}

@Composable
private fun Heading(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp)
    )
}

/** Someone else's profile (N3.2): what `PublicProfile` gives, and « Ajouter en ami ». */
@Composable
fun PublicProfileRoute(viewModel: PublicProfileViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().padding(bottom = 16.dp)) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.trades_back)) }
        ScreenTitle(stringResource(R.string.public_profile_title))
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val profile = state.profile
            when {
                profile != null -> {
                    Text(
                        profile.username,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.testTag("public_profile_username")
                    )
                    Text(profileLine(profile))
                    Text(
                        stringResource(R.string.public_profile_no_contact),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = viewModel::addFriend,
                        enabled = !state.busy && !state.requestSent,
                        modifier = Modifier.testTag(TradeTags.ADD_FRIEND)
                    ) {
                        Text(
                            stringResource(
                                if (state.requestSent) {
                                    R.string.friends_request_sent
                                } else {
                                    R.string.friends_add
                                }
                            )
                        )
                    }
                    ProblemBanner(state.problem)
                }

                state.isLoading -> LoadingLine(
                    stringResource(R.string.trades_loading),
                    "public_profile_loading"
                )

                state.missing -> Text(
                    stringResource(R.string.public_profile_missing),
                    modifier = Modifier.testTag("public_profile_missing")
                )

                else -> ProblemBanner(state.loadProblem)
            }
        }
    }
}

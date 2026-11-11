package ca.cstjean.pokeledger.ui.card

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.binders.CardBindersUiState
import ca.cstjean.pokeledger.ui.binders.CardBindersViewModel
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.DetailRow
import ca.cstjean.pokeledger.ui.common.FailureWithRetry
import ca.cstjean.pokeledger.ui.common.FinishBadge
import ca.cstjean.pokeledger.ui.common.FinishSelector
import ca.cstjean.pokeledger.ui.common.InfoPanel
import ca.cstjean.pokeledger.ui.common.LoadingLine
import ca.cstjean.pokeledger.ui.common.LocalBadge
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.cardReference
import ca.cstjean.pokeledger.ui.common.categoryLabel
import ca.cstjean.pokeledger.ui.common.finishLabel
import ca.cstjean.pokeledger.ui.common.ownedSummary
import ca.cstjean.pokeledger.ui.common.rarityLabel
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/** Test tags of the card detail. */
object CardDetailTags {
    const val BACK = "card_back"
    const val NAME = "card_name"
    const val OWNED = "card_owned"
    const val ADD = "card_add"
    const val BINDER = "card_binder"
    const val LOADING = "card_loading"
    const val ERROR = "card_error"
    const val RETRY = "card_retry"
    const val NOT_FOUND = "card_not_found"
    const val BINDERS = "card_binders"
    const val DIALOG_ERROR = "card_dialog_error"
    const val DIALOG_CANCEL = "card_dialog_cancel"
    const val QUANTITY = "card_edit_quantity"
    const val SAVE = "card_edit_save"
    const val REMOVE_CONFIRM = "card_remove_confirm"
    const val REMOVE_CANCEL = "card_remove_cancel"
    const val REMOVE_ERROR = "card_remove_error"

    const val FINISHES = "card_finishes"
    const val IMAGE = "card_image"
    const val PHOTO_SENDING = "card_photo_sending"
    const val PHOTO_ERROR = "card_photo_error"
    const val PHOTO_DONE = "card_photo_done"
    const val PHOTO_CAMERA = "card_photo_camera"
    const val PHOTO_GALLERY = "card_photo_gallery"
    const val PHOTO_REMOVE = "card_photo_remove"
    const val PHOTO_CANCEL = "card_photo_cancel"

    fun changeFinish(possessionId: String) = "card_change_finish_$possessionId"

    fun remove(possessionId: String) = "card_remove_$possessionId"

    fun photo(possessionId: String) = "card_photo_$possessionId"

    /** A chip of the finish looked at, and added by « Ajouter à ma collection ». */
    fun viewFinish(finish: Finish) = "card_view_finish_${finish.apiValue}"
}

data class CardDetailActions(
    val onBack: () -> Unit = {},
    /** « Ajouter à ma collection », with the finish chosen on the detail (P2A26E1-147). */
    val onAdd: (CatalogCard, Finish?) -> Unit = { _, _ -> },
    val onRetry: () -> Unit = {},
    val onEdit: (Possession) -> Unit = {},
    val onDismissEdit: () -> Unit = {},
    val onSelectFinish: (Finish) -> Unit = {},
    val onChangeQuantity: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onRemove: (Possession) -> Unit = {},
    val onDismissRemove: () -> Unit = {},
    val onConfirmRemove: () -> Unit = {},
    /** A card that is not owned is followed in the wishlist, which lives in the goals. */
    val onOpenGoals: () -> Unit = {}
)

/** Callbacks of the photo of a copy (P2A26E1-147). */
data class CardPhotoActions(
    val onChoose: (Possession) -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onTakePhoto: () -> Unit = {},
    val onChooseFromGallery: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onClearMessage: () -> Unit = {}
)

@Composable
@Suppress("LongParameterList", "LongMethod") // The route wires three ViewModels and the exits.
fun CardDetailRoute(
    viewModel: CardDetailViewModel,
    bindersViewModel: CardBindersViewModel,
    photoViewModel: CardPhotoViewModel,
    onBack: () -> Unit,
    onAdd: (CatalogCard, Finish?) -> Unit,
    onOpenGoals: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bindersState by bindersViewModel.state.collectAsStateWithLifecycle()
    val photoState by photoViewModel.state.collectAsStateWithLifecycle()
    // The binders are read again each time the possessions were: a removal or a merge changes them.
    val cardId = state.card?.id
    LaunchedEffect(cardId, state.owned) {
        if (cardId != null && state.owned != null) bindersViewModel.load(cardId)
    }
    // After a photo was sent or removed, the possessions (and their photos) are read again.
    LaunchedEffect(photoState.completed) {
        if (photoState.completed > 0) viewModel.refresh()
    }
    val pickers = rememberPhotoPickers(
        PhotoPickerCallbacks(
            onRead = { read ->
                when (read) {
                    is PhotoRead.Ready -> photoViewModel.send(read.upload)
                    is PhotoRead.Refused -> photoViewModel.fail(read.error)
                }
            },
            onCancelled = photoViewModel::cancelPicking,
            onFailed = photoViewModel::fail
        )
    )
    CardDetailScreen(
        state = state,
        actions = CardDetailActions(
            onBack = onBack,
            onAdd = onAdd,
            onRetry = viewModel::refresh,
            onEdit = viewModel::startEditing,
            onDismissEdit = viewModel::stopEditing,
            onSelectFinish = viewModel::selectFinish,
            onChangeQuantity = viewModel::changeQuantity,
            onSave = viewModel::saveEdits,
            onRemove = viewModel::startRemoving,
            onDismissRemove = viewModel::stopRemoving,
            onConfirmRemove = viewModel::confirmRemoval,
            onOpenGoals = onOpenGoals
        ),
        bindersState = bindersState,
        binderActions = CardBinderActions(
            onPlace = bindersViewModel::place,
            onRetry = bindersViewModel::retry,
            onClose = bindersViewModel::clearMessages,
            onSearch = bindersViewModel::search,
            onClosedByItself = bindersViewModel::consumeClose
        ),
        photoState = photoState,
        photoActions = CardPhotoActions(
            onChoose = photoViewModel::choose,
            onDismiss = photoViewModel::dismiss,
            onTakePhoto = {
                photoViewModel.startPicking()
                pickers.takePhoto()
            },
            onChooseFromGallery = {
                photoViewModel.startPicking()
                pickers.chooseFromGallery()
            },
            onRemovePhoto = photoViewModel::removePhoto,
            onClearMessage = photoViewModel::clearMessage
        )
    )
}

// « Retour » and the title; with the binder picker open, « Retour » closes the picker.
@Composable
private fun DetailHeader(onBack: () -> Unit) {
    TextButton(
        onClick = onBack,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp).testTag(CardDetailTags.BACK)
    ) {
        Text(stringResource(R.string.action_back), color = MaterialTheme.colorScheme.secondary)
    }
    ScreenTitle(stringResource(R.string.card_detail_title))
}

/** « Fiche de la carte » of the Évoli mock-up. */
@Composable
// The detail, its binders and its photos: one state and its actions each.
@Suppress("LongParameterList")
fun CardDetailScreen(
    state: CardDetailUiState,
    actions: CardDetailActions,
    modifier: Modifier = Modifier,
    bindersState: CardBindersUiState = CardBindersUiState(),
    binderActions: CardBinderActions = CardBinderActions(),
    photoState: CardPhotoUiState = CardPhotoUiState(),
    photoActions: CardPhotoActions = CardPhotoActions()
) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val possessions = state.owned?.possessions.orEmpty()
    val picking = pickerOpen && possessions.isNotEmpty()
    val closePicker = {
        pickerOpen = false
        binderActions.onClose()
    }
    // The system back closes the picker before it leaves the card.
    BackHandler(enabled = picking, onBack = closePicker)
    // After a placement that left no other binder to add the card to, the picker closes by itself.
    LaunchedEffect(bindersState.closeRequested) {
        if (bindersState.closeRequested) {
            pickerOpen = false
            binderActions.onClosedByItself()
        }
    }
    Column(modifier = modifier.fillMaxSize()) {
        DetailHeader(onBack = if (picking) closePicker else actions.onBack)
        val card = state.card
        val failure = state.failure
        when {
            picking -> AddToBinderPanel(
                possessions,
                bindersState,
                binderActions.copy(onClose = closePicker)
            )

            state.notFound -> InfoPanel(
                title = stringResource(R.string.card_not_found_title),
                message = stringResource(R.string.card_not_found_message),
                tag = CardDetailTags.NOT_FOUND
            )

            card == null && failure != null ->
                FailureWithRetry(
                    failure,
                    actions.onRetry,
                    CardDetailTags.ERROR,
                    CardDetailTags.RETRY
                )

            card == null ->
                LoadingLine(stringResource(R.string.card_loading), CardDetailTags.LOADING)

            else -> CardContent(
                card = card,
                state = state,
                actions = actions,
                bindersState = bindersState,
                onOpenPicker = { pickerOpen = true },
                photo = CardPhotoSectionState(photoState, photoActions)
            )
        }
    }
    photoState.choosing?.let { PhotoSourceDialog(it, photoActions) }
    state.editing?.let { FinishDialog(it, state, actions) }
    state.removing?.let { possession ->
        val known = bindersState.takeIf { it.failure == null && !it.isLoading }
        RemovalDialog(possession, known?.holding(possession), state, actions)
    }
}

/**
 * The finish shown first: the one owned that shines most (holo, then reverse), else normal, else the first
 * the card exists in.
 */
private fun initialFinish(card: CatalogCard, owned: OwnedCard?): Finish? =
    owned?.showcaseFinish?.takeIf { it in card.availableFinishes }
        ?: Finish.NORMAL.takeIf { it in card.availableFinishes }
        ?: card.availableFinishes.firstOrNull()

@Composable
@Suppress("LongParameterList", "LongMethod") // The sections of the detail, top to bottom.
private fun CardContent(
    card: CatalogCard,
    state: CardDetailUiState,
    actions: CardDetailActions,
    bindersState: CardBindersUiState,
    onOpenPicker: () -> Unit,
    photo: CardPhotoSectionState
) {
    // The finish looked at, and added by « Ajouter à ma collection » (P2A26E1-147).
    var chosen by rememberSaveable(card.id) { mutableStateOf<Finish?>(null) }
    val shown = chosen?.takeIf { it in card.availableFinishes } ?: initialFinish(card, state.owned)
    val shownPossession = state.owned?.possessions?.firstOrNull { it.finish == shown }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CardImage(
            imageUrl = card.imageUrl,
            cardName = card.name,
            finish = shown,
            photoUrl = shownPossession?.photoUrl,
            modifier = Modifier.width(150.dp).testTag(CardDetailTags.IMAGE)
        )
        Text(
            text = card.name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp).testTag(CardDetailTags.NAME)
        )
        Text(text = cardReference(card), style = MaterialTheme.typography.bodyMedium)
        if (card.isLocal) LocalBadge(Modifier.padding(top = 4.dp))
        Text(
            text = stringResource(R.string.card_finish_choice),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
        )
        FinishSelector(
            available = card.availableFinishes,
            selected = shown,
            onSelect = { chosen = it },
            enabled = !state.isMutating,
            chipTag = CardDetailTags::viewFinish,
            modifier = Modifier.testTag(CardDetailTags.FINISHES)
        )
        Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            DetailRow(
                stringResource(R.string.card_rarity),
                card.rarity?.let { rarityLabel(it) } ?: stringResource(R.string.card_unknown)
            )
            DetailRow(
                stringResource(R.string.card_category),
                stringResource(categoryLabel(card.category))
            )
            OwnedRows(state, actions, photo)
            DetailRow(
                stringResource(R.string.card_binders),
                bindersSummary(bindersState),
                modifier = Modifier.testTag(CardDetailTags.BINDERS)
            )
            // The last placement, once the picker closed by itself.
            bindersState.placedIn?.let {
                Text(
                    text = stringResource(R.string.card_binder_placed, it),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(vertical = 4.dp).testTag(CardBinderTags.PLACED_NOTE)
                )
            }
        }
        val owned = state.owned.takeIf { !state.isLoading }
        CardButtons(
            onAdd = { actions.onAdd(card, shown) },
            enabled = !state.isMutating,
            binder = BinderButton(
                enabled = owned?.possessions?.isNotEmpty() == true && !state.isMutating,
                unowned = owned != null && owned.possessions.isEmpty(),
                onOpenPicker = onOpenPicker,
                onOpenGoals = actions.onOpenGoals
            )
        )
    }
}

/** The binder button of the mock-up: only for a card that is owned (RM-BND-07). */
private data class BinderButton(
    val enabled: Boolean,
    val unowned: Boolean,
    val onOpenPicker: () -> Unit,
    val onOpenGoals: () -> Unit
)

// The binders holding the card, by name, or why they are not known.
@Composable
private fun bindersSummary(state: CardBindersUiState): String = when {
    state.failure != null -> stringResource(R.string.card_binders_unavailable)
    state.isLoading && state.binders.isEmpty() -> stringResource(R.string.card_loading)
    state.holdingAny.isEmpty() -> stringResource(R.string.card_binders_none)
    else -> state.holdingAny.joinToString(", ") { it.name }
}

// « Ajouter à ma collection », and « Ajouter à un classeur » of the mock-up.
@Composable
private fun CardButtons(onAdd: () -> Unit, enabled: Boolean, binder: BinderButton) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = onAdd,
            enabled = enabled,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .height(52.dp)
                .testTag(CardDetailTags.ADD)
        ) {
            Text(stringResource(R.string.card_add_to_collection))
        }
        Button(
            onClick = binder.onOpenPicker,
            enabled = binder.enabled,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = if (binder.unowned) 8.dp else 12.dp)
                .height(52.dp)
                .testTag(CardDetailTags.BINDER)
        ) {
            Text(stringResource(R.string.card_add_to_binder))
        }
        if (binder.unowned) UnownedNote(binder.onOpenGoals)
    }
}

// RM-BND-07: a card not owned never enters a binder (no quantity 0); it is followed in the wishlist.
@Composable
private fun UnownedNote(onOpenGoals: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.card_unowned_note),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag(CardBinderTags.UNOWNED_NOTE)
        )
        TextButton(
            onClick = onOpenGoals,
            modifier = Modifier.testTag(CardBinderTags.OPEN_GOALS)
        ) {
            Text(
                text = stringResource(R.string.card_open_goals),
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
@Suppress("LongMethod") // One row per copy: its badge, then its photo, edit and remove buttons.
private fun OwnedRows(
    state: CardDetailUiState,
    actions: CardDetailActions,
    photo: CardPhotoSectionState
) {
    val failure = state.failure
    val owned = state.owned.takeIf { !state.isLoading }
    val value = when {
        owned != null && owned.possessions.isNotEmpty() -> ownedSummary(owned)
        owned != null -> stringResource(R.string.card_owned_none)
        failure != null -> stringResource(R.string.card_owned_unavailable)
        else -> stringResource(R.string.card_loading)
    }
    Column(modifier = Modifier.testTag(CardDetailTags.OWNED)) {
        DetailRow(stringResource(R.string.card_owned), value)
        if (failure != null) {
            FailureWithRetry(failure, actions.onRetry, CardDetailTags.ERROR, CardDetailTags.RETRY)
        }
        PhotoStatus(photo)
        owned?.possessions?.forEach { possession ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FinishBadge(
                    finish = possession.finish,
                    text = stringResource(
                        R.string.owned_finish_count,
                        stringResource(finishLabel(possession.finish)),
                        possession.quantity
                    ),
                    modifier = Modifier.weight(1f, fill = false)
                )
                TextButton(
                    onClick = { photo.actions.onChoose(possession) },
                    enabled = !photo.state.isSending && !state.isMutating,
                    modifier = Modifier.testTag(CardDetailTags.photo(possession.id))
                ) {
                    Text(
                        text = stringResource(
                            if (possession.photoUrl != null) {
                                R.string.card_photo_change
                            } else {
                                R.string.card_photo_add
                            }
                        ),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                TextButton(
                    onClick = { actions.onEdit(possession) },
                    modifier = Modifier.testTag(CardDetailTags.changeFinish(possession.id))
                ) {
                    Text(
                        text = stringResource(R.string.inventory_edit),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                TextButton(
                    onClick = { actions.onRemove(possession) },
                    modifier = Modifier.testTag(CardDetailTags.remove(possession.id))
                ) {
                    Text(
                        stringResource(R.string.inventory_remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private val previewCard = CatalogCard(
    id = "sv3pt5-133",
    name = "Eevee",
    collectorNumber = "133/165",
    setName = "151",
    category = CardCategory.POKEMON,
    rarity = "Common",
    availableFinishes = Finish.entries,
    isLocal = false
)

@Preview(showBackground = true)
@Composable
private fun CardDetailScreenPreview() {
    PokeLedgerTheme {
        CardDetailScreen(
            state = CardDetailUiState(
                card = previewCard,
                owned = OwnedCard(
                    previewCard,
                    listOf(
                        Possession("1", previewCard, Finish.NORMAL, 1),
                        Possession("2", previewCard, Finish.HOLO, 1)
                    )
                ),
                isLoading = false
            ),
            actions = CardDetailActions()
        )
    }
}

package ca.cstjean.pokeledger.ui.addcard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish

/** Test tags of the "add a card" screens. */
object AddCardTags {
    const val IMAGE = "add_card_image"
    const val QUERY = "add_query"
    const val SEARCH = "add_search"
    const val SEARCH_FAILURE = "add_search_failure"
    const val SEARCH_RETRY = "add_search_retry"
    const val EMPTY = "add_empty"
    const val MORE = "add_more"
    const val MANUAL_OPEN = "add_manual_open"
    const val CHANGE_CARD = "add_change_card"
    const val QUANTITY = "add_quantity"
    const val MINUS = "add_minus"
    const val PLUS = "add_plus"
    const val CONFIRM = "add_confirm"
    const val FAILURE = "add_failure"
    const val SCAN_PHOTO = "add_scan_photo"
    const val PHOTO_FAILURE = "add_photo_failure"
    const val PHOTO_RETRY = "add_photo_retry"
    const val PHOTO_SKIP = "add_photo_skip"
    const val MANUAL_NOTICE = "manual_notice"
    const val MANUAL_NAME = "manual_name"
    const val MANUAL_NUMBER = "manual_number"
    const val MANUAL_RARITY = "manual_rarity"
    const val MANUAL_SUBMIT = "manual_submit"
    const val MANUAL_FAILURE = "manual_failure"
    const val MANUAL_UNAVAILABLE = "manual_unavailable"
    const val MANUAL_FOUND = "manual_found"

    fun card(id: String) = "add_card_$id"

    fun match(id: String) = "manual_match_$id"

    fun category(category: CardCategory) = "manual_category_${category.apiValue}"
}

/** What the scan hands to the add flow: a candidate the user picked, or the name to search by hand. */
data class AddCardStart(
    val card: CatalogCard? = null,
    val query: String = "",
    /** The finish chosen on the card detail, preselected in the details step (P2A26E1-147). */
    val finish: Finish? = null,
    /** Opened from the scan: the photo of the scan may become the photo of the copy (P2A26E1-147). */
    val fromScan: Boolean = false
)

/** Callbacks of [AddCardScreen], grouped so the screen stays independent from the ViewModel. */
data class AddCardActions(
    val onBack: () -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onSelectCard: (CatalogCard) -> Unit = {},
    val onOpenManual: () -> Unit = {},
    val onSelectFinish: (Finish) -> Unit = {},
    val onQuantityChange: (String) -> Unit = {},
    val onIncrease: () -> Unit = {},
    val onDecrease: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onUseScanPhotoChange: (Boolean) -> Unit = {},
    val onRetryPhoto: () -> Unit = {},
    val onSkipPhoto: () -> Unit = {},
    val onManualNameChange: (String) -> Unit = {},
    val onManualNumberChange: (String) -> Unit = {},
    val onManualRarityChange: (String) -> Unit = {},
    val onManualCategoryChange: (CardCategory) -> Unit = {},
    val onManualSetChange: (String) -> Unit = {},
    val onReloadManualSets: () -> Unit = {},
    val onSubmitManual: () -> Unit = {}
)

/**
 * The "add a card" flow bound to [AddCardViewModel]. [flowId] gives each flow its own ViewModel:
 * leaving and coming back starts from an empty search. [onClose] leaves the flow without adding
 * anything; [onAdded] is called once the possession exists. [start] comes from the
 * scan: a candidate the user picked, or the name to search by hand when nothing matched.
 */
@Composable
fun AddCardRoute(
    flowId: Int,
    onClose: () -> Unit,
    onAdded: () -> Unit,
    start: AddCardStart = AddCardStart(),
    viewModel: AddCardViewModel = hiltViewModel(key = "add-card-$flowId")
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(flowId) {
        viewModel.start(start.card, start.query, start.finish, start.fromScan)
    }
    LaunchedEffect(state.added) { if (state.added != null) onAdded() }
    val back = { if (!viewModel.onBack()) onClose() }
    BackHandler(onBack = back)
    AddCardScreen(
        state = state,
        actions = AddCardActions(
            onBack = back,
            onQueryChange = viewModel::onQueryChange,
            onSearch = viewModel::search,
            onLoadMore = viewModel::loadMore,
            onSelectCard = viewModel::selectCard,
            onOpenManual = viewModel::openManual,
            onSelectFinish = viewModel::selectFinish,
            onQuantityChange = viewModel::onQuantityChange,
            onIncrease = viewModel::increaseQuantity,
            onDecrease = viewModel::decreaseQuantity,
            onConfirm = viewModel::confirm,
            onUseScanPhotoChange = viewModel::onUseScanPhotoChange,
            onRetryPhoto = viewModel::retryPhoto,
            onSkipPhoto = viewModel::skipPhoto,
            onManualNameChange = viewModel::onManualNameChange,
            onManualNumberChange = viewModel::onManualNumberChange,
            onManualRarityChange = viewModel::onManualRarityChange,
            onManualCategoryChange = viewModel::onManualCategoryChange,
            onManualSetChange = viewModel::onManualSetChange,
            onReloadManualSets = viewModel::loadManualSets,
            onSubmitManual = viewModel::submitManual
        )
    )
}

@Composable
fun AddCardScreen(state: AddCardUiState, actions: AddCardActions, modifier: Modifier = Modifier) {
    val title = when (state.step) {
        AddStep.SEARCH -> R.string.add_search_title
        AddStep.DETAILS -> R.string.add_details_title
        AddStep.MANUAL -> R.string.manual_title
    }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // « ‹ » does what Android's back does: back a step, then leaves.
            androidx.compose.foundation.layout.Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                ca.cstjean.pokeledger.ui.common.BackPill(
                    actions.onBack,
                    Modifier.padding(end = 12.dp)
                )
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
            }
            when (state.step) {
                AddStep.SEARCH -> SearchStep(state, actions)
                AddStep.DETAILS -> DetailsStep(state, actions)
                AddStep.MANUAL -> ManualStep(state.manual, actions)
            }
        }
    }
}

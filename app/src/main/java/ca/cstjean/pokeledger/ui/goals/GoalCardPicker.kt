package ca.cstjean.pokeledger.ui.goals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.ui.common.CardImage
import ca.cstjean.pokeledger.ui.common.CardSummary
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.common.PrimaryPill
import ca.cstjean.pokeledger.ui.common.ScreenTitle
import ca.cstjean.pokeledger.ui.common.SecondaryPill
import ca.cstjean.pokeledger.ui.common.finishLabel
import kotlinx.coroutines.delay

/**
 * « Ajouter des cartes » of the goal editor (P2A26E1-152): the catalogue — its extensions, search and filters —
 * in which a card opens a sheet whose only action is « Ajouter à l'objectif » (no binder, no collection). The
 * user stays in it to add several cards; a card already in the goal is marked. « Terminer » (in the title) returns
 * to the cards of the goal. Android's back closes the sheet,
 * goes from the cards to the extensions, then returns to the cards of the goal.
 */
@Composable
internal fun GoalCardPicker(
    state: GoalEditorUiState,
    actions: GoalEditorActions,
    catalogue: @Composable (GoalCatalogue) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var opened by remember { mutableStateOf<CatalogCard?>(null) }
    var added by remember { mutableStateOf<CatalogCard?>(null) }
    val inGoalLabel = stringResource(R.string.goal_in_goal)
    val inGoal = { card: CatalogCard -> state.targets.any { it.card.id == card.id } }
    // Registered first: the catalogue (cards → extensions) and the sheet take the back before it.
    BackHandler(onBack = onClose)
    Surface(
        modifier = modifier.fillMaxSize().testTag(GoalEditorTags.PICKER),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // Under the sheet, the catalogue stays composed (its scroll is kept) but is out of reach of TalkBack.
            Box(
                modifier = if (opened != null) Modifier.clearAndSetSemantics {} else Modifier
            ) {
                catalogue(
                    GoalCatalogue(
                        onOpenCard = { opened = it },
                        cardBadge = { card -> inGoalLabel.takeIf { inGoal(card) } },
                        done = {
                            PillButton(
                                text = stringResource(R.string.goal_picker_done),
                                onClick = onClose,
                                tag = GoalEditorTags.PICKER_DONE
                            )
                        }
                    )
                )
            }
            added?.let { AddedNotice(it, onShown = { added = null }) }
            opened?.let { card ->
                BackHandler { opened = null }
                GoalCardSheet(
                    card = card,
                    inGoal = inGoal(card),
                    onAdd = {
                        actions.onAddCard(card)
                        opened = null
                        added = card
                    }
                )
            }
        }
    }
}

// « Eevee ajoutée à l'objectif. », for two seconds, at the bottom of the catalogue.
@Composable
private fun BoxScope.AddedNotice(card: CatalogCard, onShown: () -> Unit) {
    LaunchedEffect(card) {
        delay(NOTICE_MILLIS)
        onShown()
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 6.dp,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(16.dp)
            .testTag(GoalEditorTags.PICKER_ADDED)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(
            text = stringResource(R.string.goal_picker_added, card.name),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }
}

/** A card of the catalogue, seen from a goal: its picture, what identifies it, and « Ajouter à l'objectif ». */
@Composable
private fun GoalCardSheet(card: CatalogCard, inGoal: Boolean, onAdd: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize().testTag(GoalEditorTags.SHEET),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ScreenTitle(stringResource(R.string.card_detail_title))
            CardImage(
                imageUrl = card.imageUrl,
                cardName = card.name,
                modifier = Modifier.width(SHEET_IMAGE_WIDTH)
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CardSummary(card)
                if (card.availableFinishes.isNotEmpty()) {
                    Text(
                        text = card.availableFinishes.map { stringResource(finishLabel(it)) }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (inGoal) {
                    // Already wanted: its quantity is changed in the goal, never by adding it twice (RM-GOL-08).
                    SecondaryPill(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.fillMaxWidth().testTag(GoalEditorTags.SHEET_IN_GOAL)
                    ) {
                        Text(stringResource(R.string.goal_in_goal))
                    }
                } else {
                    PrimaryPill(
                        onClick = onAdd,
                        modifier = Modifier.fillMaxWidth().testTag(GoalEditorTags.SHEET_ADD)
                    ) {
                        Text(stringResource(R.string.goal_sheet_add))
                    }
                }
            }
        }
    }
}

private val SHEET_IMAGE_WIDTH = 200.dp

/**
 * What the catalogue of « Ajouter des cartes » is drawn with: [onOpenCard] opens the sheet of a card, [cardBadge]
 * marks a card already in the goal, and [done] (« Terminer ») goes back to the cards of the goal.
 */
class GoalCatalogue(
    val onOpenCard: (CatalogCard) -> Unit,
    val cardBadge: (CatalogCard) -> String?,
    val done: @Composable () -> Unit
)

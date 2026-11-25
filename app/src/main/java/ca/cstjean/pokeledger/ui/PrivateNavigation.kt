package ca.cstjean.pokeledger.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.ui.addcard.AddCardRoute
import ca.cstjean.pokeledger.ui.addcard.AddCardStart
import ca.cstjean.pokeledger.ui.binders.BinderDetailRoute
import ca.cstjean.pokeledger.ui.binders.BinderDetailViewModel
import ca.cstjean.pokeledger.ui.binders.BindersRoute
import ca.cstjean.pokeledger.ui.binders.BindersViewModel
import ca.cstjean.pokeledger.ui.binders.CardBindersViewModel
import ca.cstjean.pokeledger.ui.card.CardDetailRoute
import ca.cstjean.pokeledger.ui.card.CardDetailViewModel
import ca.cstjean.pokeledger.ui.card.CardPhotoViewModel
import ca.cstjean.pokeledger.ui.catalogue.CatalogueRoute
import ca.cstjean.pokeledger.ui.catalogue.CatalogueViewModel
import ca.cstjean.pokeledger.ui.collection.ImportButton
import ca.cstjean.pokeledger.ui.collection.ImportTags
import ca.cstjean.pokeledger.ui.collection.ImportViewModel
import ca.cstjean.pokeledger.ui.collection.StatisticsRoute
import ca.cstjean.pokeledger.ui.collection.StatisticsViewModel
import ca.cstjean.pokeledger.ui.common.PillButton
import ca.cstjean.pokeledger.ui.goals.GoalDetailRoute
import ca.cstjean.pokeledger.ui.goals.GoalDetailViewModel
import ca.cstjean.pokeledger.ui.goals.GoalEditorRoute
import ca.cstjean.pokeledger.ui.goals.GoalsRoute
import ca.cstjean.pokeledger.ui.goals.GoalsViewModel
import ca.cstjean.pokeledger.ui.history.HistoryRoute
import ca.cstjean.pokeledger.ui.history.HistoryViewModel
import ca.cstjean.pokeledger.ui.inventory.CollectionTab
import ca.cstjean.pokeledger.ui.inventory.DuplicatesViewModel
import ca.cstjean.pokeledger.ui.inventory.InventoryExportButton
import ca.cstjean.pokeledger.ui.inventory.InventoryExportStatus
import ca.cstjean.pokeledger.ui.inventory.InventoryExportViewModel
import ca.cstjean.pokeledger.ui.inventory.InventoryRoute
import ca.cstjean.pokeledger.ui.inventory.InventoryViewModel
import ca.cstjean.pokeledger.ui.inventory.SetInventoryRoute
import ca.cstjean.pokeledger.ui.inventory.SetInventoryViewModel
import ca.cstjean.pokeledger.ui.more.AccountPreferencesViewModel
import ca.cstjean.pokeledger.ui.more.AppLanguage
import ca.cstjean.pokeledger.ui.more.AppLanguages
import ca.cstjean.pokeledger.ui.more.DeleteAccountRoute
import ca.cstjean.pokeledger.ui.more.DeleteAccountViewModel
import ca.cstjean.pokeledger.ui.more.MoreActions
import ca.cstjean.pokeledger.ui.more.MoreScreen
import ca.cstjean.pokeledger.ui.profile.AvatarEditor
import ca.cstjean.pokeledger.ui.profile.ProfileRoute
import ca.cstjean.pokeledger.ui.profile.ProfileViewModel
import ca.cstjean.pokeledger.ui.scan.ScanRoute
import ca.cstjean.pokeledger.ui.theme.ThemeRoute
import ca.cstjean.pokeledger.ui.theme.ThemeViewModel
import ca.cstjean.pokeledger.ui.trades.AddFriendViewModel
import ca.cstjean.pokeledger.ui.trades.FriendsRoute
import ca.cstjean.pokeledger.ui.trades.FriendsViewModel
import ca.cstjean.pokeledger.ui.trades.PublicProfileRoute
import ca.cstjean.pokeledger.ui.trades.PublicProfileViewModel
import ca.cstjean.pokeledger.ui.trades.SharedBinders
import ca.cstjean.pokeledger.ui.trades.TradesTab
import ca.cstjean.pokeledger.ui.trades.TradesTabCallbacks
import ca.cstjean.pokeledger.ui.trades.TradesTabState
import ca.cstjean.pokeledger.ui.trades.TradesViewModel
import ca.cstjean.pokeledger.ui.valuation.ValuationRoute
import ca.cstjean.pokeledger.ui.valuation.ValuationViewModel
import java.util.UUID
import kotlin.random.Random

/**
 * The private screens, without a navigation library: the bottom bar chooses a tab; the card detail opens
 * over a tab (the bar stays), the addition of a card and the goal form take the whole screen. « Back »
 * closes what is open, then returns to Collection; from Collection it leaves the app (see [AppRoot]).
 * The ViewModels of the tabs are keyed by this session, so another account never sees the previous one's
 * criteria or lists.
 */
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod") // A flat routing table: one branch per screen.
fun PrivateNavigation(user: SessionUser, onSignOut: () -> Unit) {
    val session = rememberSaveable { UUID.randomUUID().toString() }
    var tab by rememberSaveable { mutableStateOf(MainTab.COLLECTION) }

    // Kept here: the Collection leaves the composition while a card is open, its tab must not.
    var collectionTab by rememberSaveable { mutableStateOf(CollectionTab.INVENTORY) }
    // The card detail open over the tab, if any.
    var detailCardId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailCard by remember { mutableStateOf<CatalogCard?>(null) }
    var detailVisit by rememberSaveable { mutableIntStateOf(0) }
    var detailCanAdd by rememberSaveable { mutableStateOf(false) }
    // Each flow and each form gets its own ViewModel; the counters start at a value of this session.
    var addFlow by rememberSaveable { mutableIntStateOf(Random.nextInt(1, Int.MAX_VALUE / 2)) }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    var addStart by remember { mutableStateOf(AddCardStart()) }
    // The addition was opened from the scan: once added, the next scan starts from the camera.
    var addFromScan by rememberSaveable { mutableStateOf(false) }
    var scanFlow by rememberSaveable { mutableIntStateOf(Random.nextInt(1, Int.MAX_VALUE / 2)) }
    var editorVisit by rememberSaveable { mutableIntStateOf(Random.nextInt(1, Int.MAX_VALUE / 2)) }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editedGoal by rememberSaveable { mutableStateOf<String?>(null) }
    var goalSaved by rememberSaveable { mutableStateOf(false) }
    // The goal whose page is open in Objectifs, if any; it is read again each time it is shown.
    var openGoalId by rememberSaveable { mutableStateOf<String?>(null) }
    // The binder open in Collection, if any; its content is read again each time it is shown.
    var binderId by rememberSaveable { mutableStateOf<String?>(null) }
    // The extension open from « Par extension » (its key, and its name: null for the personal cards), if any.
    var openSetKey by rememberSaveable { mutableStateOf<String?>(null) }
    var openSetName by rememberSaveable { mutableStateOf<String?>(null) }
    // The history, open over the « Plus » tab (read only: there is no restoration).
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    var valuationOpen by rememberSaveable { mutableStateOf(false) }
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var themeOpen by rememberSaveable { mutableStateOf(false) }
    var profileVisit by rememberSaveable { mutableIntStateOf(0) }
    // Échanges: the offer, proposal or profile open over the tab, « Nouvelle offre », and Plus › Amis.
    var tradeOfferId by rememberSaveable { mutableStateOf<String?>(null) }
    var tradeProposalId by rememberSaveable { mutableStateOf<String?>(null) }
    var newOfferOpen by rememberSaveable { mutableStateOf(false) }
    var publicProfileId by rememberSaveable { mutableStateOf<String?>(null) }
    var friendsOpen by rememberSaveable { mutableStateOf(false) }
    var tradeVisit by rememberSaveable { mutableIntStateOf(0) }
    var offerVisit by rememberSaveable { mutableIntStateOf(0) }
    var pendingBinderTab by remember { mutableStateOf<MainTab?>(null) }
    // Plus › Statistiques (the import is a dialog of the Collection).
    var statisticsOpen by rememberSaveable { mutableStateOf(false) }
    var toolsVisit by rememberSaveable { mutableIntStateOf(0) }

    val inventory = hiltViewModel<InventoryViewModel>(key = "inventory-$session")
    val export = hiltViewModel<InventoryExportViewModel>(key = "inventory-export-$session")
    val importer = hiltViewModel<ImportViewModel>(key = "import-$session")
    val duplicates = hiltViewModel<DuplicatesViewModel>(key = "duplicates-$session")
    val catalogue = hiltViewModel<CatalogueViewModel>(key = "catalogue-$session")
    val goals = hiltViewModel<GoalsViewModel>(key = "goals-$session")
    val goalDetail = hiltViewModel<GoalDetailViewModel>(key = "goal-detail-$session")
    val binders = hiltViewModel<BindersViewModel>(key = "binders-$session")
    val binderDetail = hiltViewModel<BinderDetailViewModel>(key = "binder-detail-$session")
    val binderState by binderDetail.state.collectAsStateWithLifecycle()
    val setInventory = hiltViewModel<SetInventoryViewModel>(key = "set-inventory-$session")
    val history = hiltViewModel<HistoryViewModel>(key = "history-$session")
    val valuation = hiltViewModel<ValuationViewModel>(key = "valuation-$session")
    // The theme is not tied to the session: the activity's instance is shared with the theme applied to the app.
    val theme =
        hiltViewModel<ThemeViewModel>(requireNotNull(LocalActivity.current as? ComponentActivity))
    val profile = hiltViewModel<ProfileViewModel>(key = "profile-$session-$profileVisit")
    val preferences = hiltViewModel<AccountPreferencesViewModel>(key = "preferences-$session")
    val deleteAccount = hiltViewModel<DeleteAccountViewModel>(key = "delete-account-$session")
    var deleteAccountOpen by rememberSaveable { mutableStateOf(false) }
    if (deleteAccountOpen) {
        DeleteAccountRoute(deleteAccount, onDismiss = { deleteAccountOpen = false })
    }
    AccountPreferencesEffect(preferences, theme)
    val trades = hiltViewModel<TradesViewModel>(key = "trades-$session")
    val addFriend = hiltViewModel<AddFriendViewModel>(key = "add-friend-$session")

    // The detail opened from the catalogue, or on a missing card of a goal, offers « Ajouter à ma collection »;
    // from the collection it does not.
    fun openCard(card: CatalogCard, canAdd: Boolean = false) {
        detailCanAdd = canAdd
        detailVisit++
        detailCard = card
        detailCardId = card.id
    }

    fun openAdd(
        card: CatalogCard?,
        query: String = "",
        fromScan: Boolean = false,
        finish: Finish? = null
    ) {
        addFlow++
        addStart = AddCardStart(card, query, finish, fromScan)
        addFromScan = fromScan
        addOpen = true
    }

    fun navigate(next: MainTab) {
        // Each visit to the Scan tab starts from the camera; coming back from the addition keeps the candidates.
        if (next == MainTab.SCAN && tab != MainTab.SCAN) scanFlow++
        detailCardId = null
        binderId = null
        openSetKey = null
        historyOpen = false
        valuationOpen = false
        statisticsOpen = false
        profileOpen = false
        themeOpen = false
        tradeOfferId = null
        tradeProposalId = null
        newOfferOpen = false
        publicProfileId = null
        friendsOpen = false
        openGoalId = null
        goalSaved = false
        tab = next
    }

    fun select(next: MainTab) {
        if (binderId != null && binderState.isEditing) {
            if (binderState.isSaving) return
            if (binderState.hasChanges) {
                pendingBinderTab = next
                binderDetail.cancelEditing()
                return
            }
            binderDetail.discardChanges()
        }
        navigate(next)
    }

    LaunchedEffect(binderState.isEditing, binderState.askDiscard, pendingBinderTab) {
        val next = pendingBinderTab ?: return@LaunchedEffect
        if (!binderState.isEditing) {
            pendingBinderTab = null
            navigate(next)
        } else if (!binderState.askDiscard) {
            pendingBinderTab = null
        }
    }

    BackHandler(enabled = !addOpen && !editorOpen && detailCardId != null) { detailCardId = null }
    BackHandler(
        enabled =
            !addOpen && !editorOpen && detailCardId == null && tab != MainTab.COLLECTION
    ) {
        select(MainTab.COLLECTION)
    }
    // Back from a binder closes it; while the placement is being edited it first asks about the moves.
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && binderId != null) {
        if (binderState.isEditing) binderDetail.cancelEditing() else binderId = null
    }
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && openSetKey != null) {
        openSetKey = null
    }
    // Back from the page of a goal returns to the goals.
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && openGoalId != null) {
        openGoalId = null
    }
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && statisticsOpen) {
        statisticsOpen = false
    }
    BackHandler(enabled = editorOpen) {
        goalSaved = false
        editorOpen = false
    }
    // Back from the history returns to « Plus », not to Collection.
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && historyOpen) {
        historyOpen = false
    }
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && profileOpen) {
        profileOpen = false
    }
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && themeOpen) {
        themeOpen = false
    }
    // Back from a page of Échanges or Amis: the profile first, then the offer or proposal, then the list.
    val tradePageOpen =
        publicProfileId != null || tradeOfferId != null || tradeProposalId != null ||
            newOfferOpen || friendsOpen
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && tradePageOpen) {
        when {
            publicProfileId != null -> publicProfileId = null
            tradeOfferId != null -> tradeOfferId = null
            tradeProposalId != null -> tradeProposalId = null
            newOfferOpen -> newOfferOpen = false
            else -> friendsOpen = false
        }
    }
    fun openTradePage(offer: String? = null, proposal: String? = null, profileId: String? = null) {
        tradeVisit++
        if (offer != null) {
            tradeOfferId = offer
            offerVisit = tradeVisit
        }
        if (proposal != null) tradeProposalId = proposal
        if (profileId != null) publicProfileId = profileId
    }
    BackHandler(enabled = !addOpen && !editorOpen && detailCardId == null && valuationOpen) {
        valuationOpen = false
    }

    when {
        editorOpen -> GoalEditorRoute(
            editorKey = editorVisit,
            goalId = editedGoal,
            onClose = {
                goalSaved = false
                editorOpen = false
            },
            onSaved = {
                // « Objectif enregistré » is announced by the list; saved from the page of a goal, that page
                // shows the goal as saved, and nothing is announced later on the list.
                goalSaved = openGoalId == null
                editorOpen = false
            }
        )

        addOpen -> AddCardRoute(
            flowId = addFlow,
            start = addStart,
            onClose = { addOpen = false },
            onAdded = {
                addOpen = false
                if (addFromScan) {
                    scanFlow++
                    select(MainTab.COLLECTION)
                }
            }
        )

        else -> MainScaffold(tab = tab, onSelect = ::select) {
            val cardId = detailCardId
            if (cardId != null) {
                val detail = hiltViewModel<CardDetailViewModel>(key = "card-$session-$detailVisit")
                val cardBinders =
                    hiltViewModel<CardBindersViewModel>(key = "card-binders-$session-$detailVisit")
                val cardPhoto =
                    hiltViewModel<CardPhotoViewModel>(key = "card-photo-$session-$detailVisit")
                // Also when coming back from an addition: the copies owned are read again.
                LaunchedEffect(cardId) { detail.open(cardId, detailCard) }
                CardDetailRoute(
                    viewModel = detail,
                    bindersViewModel = cardBinders,
                    photoViewModel = cardPhoto,
                    onAdd = if (detailCanAdd) {
                        { card, finish -> openAdd(card, finish = finish) }
                    } else {
                        null
                    },
                    onOpenGoals = { select(MainTab.GOALS) }
                )
            } else {
                when (tab) {
                    MainTab.COLLECTION -> {
                        val openBinder = binderId
                        if (openBinder != null) {
                            LaunchedEffect(openBinder) { binderDetail.open(openBinder) }
                            BinderDetailRoute(
                                viewModel = binderDetail,
                                onOpenCard = ::openCard
                            )
                        } else if (openSetKey != null) {
                            val setKey = checkNotNull(openSetKey)
                            LaunchedEffect(setKey) { setInventory.open(setKey, openSetName) }
                            SetInventoryRoute(
                                viewModel = setInventory,
                                onOpenCard = { openCard(it.card) }
                            )
                        } else {
                            InventoryRoute(
                                inventory = inventory,
                                duplicates = duplicates,
                                selected = collectionTab,
                                onSelectTab = { collectionTab = it },
                                // « + Ajouter » opens the catalogue (then « Ajouter à ma collection »).
                                onAdd = { select(MainTab.CATALOGUE) },
                                onOpenCard = { openCard(it.card) },
                                onOpenSet = {
                                    openSetName = it.setName
                                    openSetKey = it.key
                                },
                                exportAction = {
                                    ImportButton(importer)
                                    InventoryExportButton(export)
                                },
                                exportStatus = { InventoryExportStatus(export) },
                                bindersContent = {
                                    LaunchedEffect(Unit) { binders.open() }
                                    BindersRoute(binders, onOpenBinder = { binderId = it.id })
                                }
                            )
                        }
                    }

                    MainTab.CATALOGUE -> CatalogueRoute(
                        catalogue,
                        onOpenCard = { openCard(it, canAdd = true) }
                    )

                    MainTab.SCAN -> ScanRoute(
                        flowId = scanFlow,
                        onClose = { select(MainTab.COLLECTION) },
                        onPick = { openAdd(it, fromScan = true) },
                        // « Rechercher à la main » opens the catalogue, like « + Ajouter » of the collection,
                        // searching for the name that was read, if any.
                        onManualSearch = { name ->
                            catalogue.reset()
                            if (name.isNotBlank()) catalogue.onTextChange(name)
                            select(MainTab.CATALOGUE)
                        }
                    )

                    MainTab.GOALS -> {
                        fun edit(goalId: String?) {
                            editorVisit++
                            editedGoal = goalId
                            goalSaved = false
                            editorOpen = true
                        }
                        val goalId = openGoalId
                        if (goalId != null) {
                            // Also after the editor: the page shows the goal as saved.
                            LaunchedEffect(goalId) { goalDetail.open(goalId) }
                            GoalDetailRoute(
                                viewModel = goalDetail,
                                goalId = goalId,
                                onEdit = { edit(goalId) },
                                // A missing card can be added to the collection from its detail.
                                onOpenCard = { card ->
                                    openCard(
                                        card,
                                        canAdd = goalDetail.state.value.isMissing(card.id)
                                    )
                                }
                            )
                        } else {
                            LaunchedEffect(Unit) { goals.open(goalSaved) }
                            GoalsRoute(
                                viewModel = goals,
                                onCreate = { edit(null) },
                                onOpen = { openGoalId = it.id },
                                onEdit = { edit(it.id) }
                            )
                        }
                    }

                    MainTab.TRADES -> TradesTab(
                        TradesTabState(
                            tradeOfferId,
                            tradeProposalId,
                            newOfferOpen,
                            publicProfileId,
                            tradeVisit,
                            session,
                            offerVisit = offerVisit
                        ),
                        trades = trades,
                        addFriend = addFriend,
                        callbacks = TradesTabCallbacks(
                            openOffer = { openTradePage(offer = it) },
                            openProposal = { openTradePage(proposal = it) },
                            openProfile = { openTradePage(profileId = it) },
                            openCard = ::openCard,
                            openNewOffer = {
                                tradeVisit++
                                newOfferOpen = true
                            },
                            closeOffer = { tradeOfferId = null },
                            closeProposal = { tradeProposalId = null },
                            closeProfile = { publicProfileId = null },
                            closeNewOffer = { newOfferOpen = false },
                            published = {
                                newOfferOpen = false
                                openTradePage(offer = it)
                            }
                        )
                    )

                    MainTab.MORE -> when {
                        themeOpen -> ThemeRoute(
                            viewModel = theme,
                            onBack = { themeOpen = false },
                            onApplied = preferences::saveTheme
                        )

                        valuationOpen -> ValuationRoute(
                            viewModel = valuation,
                            onBack = { valuationOpen = false }
                        )

                        publicProfileId != null -> {
                            val viewModel =
                                hiltViewModel<PublicProfileViewModel>(
                                    key = "public-profile-$session-$tradeVisit"
                                )
                            LaunchedEffect(publicProfileId) {
                                viewModel.open(checkNotNull(publicProfileId))
                            }
                            PublicProfileRoute(viewModel, onBack = {
                                publicProfileId = null
                            }, binders = {
                                SharedBinders(
                                    it,
                                    hiltViewModel(key = "shared-$session-$tradeVisit-${it.id}")
                                )
                            })
                        }

                        statisticsOpen -> StatisticsRoute(
                            viewModel = hiltViewModel<StatisticsViewModel>(
                                key = "statistics-$session-$toolsVisit"
                            ),
                            onBack = { statisticsOpen = false }
                        )

                        friendsOpen -> FriendsRoute(
                            viewModel = hiltViewModel<FriendsViewModel>(
                                key = "friends-$session-$tradeVisit"
                            ),
                            onBack = { friendsOpen = false },
                            onOpenProfile = { openTradePage(profileId = it) }
                        )

                        profileOpen -> ProfileRoute(
                            viewModel = profile,
                            onBack = { profileOpen = false },
                            avatar = { p, enabled, saved ->
                                AvatarEditor(p, enabled, saved)
                            }
                        )

                        historyOpen -> HistoryRoute(
                            viewModel = history,
                            onBack = { historyOpen = false }
                        )

                        else -> {
                            // Reloaded on every return to « Plus »: a photo just changed shows at once.
                            LaunchedEffect(profile) { profile.load() }
                            val account = profile.state.collectAsStateWithLifecycle().value.profile
                            MoreScreen(
                                user = user,
                                account = account,
                                actions = MoreActions(
                                    onSignOut = onSignOut,
                                    onOpenHistory = { historyOpen = true },
                                    onOpenValuation = { valuationOpen = true },
                                    onOpenTheme = { themeOpen = true },
                                    onLanguageChosen = preferences::saveLanguage,
                                    onDeleteAccount = { deleteAccountOpen = true },
                                    onOpenStatistics = {
                                        toolsVisit++
                                        statisticsOpen = true
                                    },
                                    onOpenFriends = {
                                        tradeVisit++
                                        friendsOpen = true
                                    },
                                    onOpenProfile = {
                                        profileVisit++
                                        profileOpen = true
                                    }
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * At sign-in, the theme and the language kept on the account replace the phone's, once per session. The
 * language changes only when it differs: applying it recreates the activity.
 */
@Composable
private fun AccountPreferencesEffect(
    preferences: AccountPreferencesViewModel,
    theme: ThemeViewModel
) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val toApply by preferences.toApply.collectAsStateWithLifecycle()
    LaunchedEffect(toApply) {
        val account = toApply ?: return@LaunchedEffect
        preferences.applied()
        theme.adopt(account.themeKey, account.dark)
        val language = AppLanguage.fromTag(account.languageTag)
        if (activity != null && language != AppLanguages.current(context)) {
            AppLanguages.choose(activity, language)
        }
    }
}

/** A tab and the bottom bar of the mock-up. */
@Composable
private fun MainScaffold(
    tab: MainTab,
    onSelect: (MainTab) -> Unit,
    content: @Composable () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) { content() }
            BottomBar(tab, onSelect)
        }
    }
}

@Composable
private fun BottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                )
            )
            .padding(vertical = 8.dp)
            .testTag(AppTags.BOTTOM_BAR),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        MainTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tab) })
                    .padding(vertical = 4.dp)
                    .testTag(tab.tag)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        painter = painterResource(tab.icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = stringResource(tab.label),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

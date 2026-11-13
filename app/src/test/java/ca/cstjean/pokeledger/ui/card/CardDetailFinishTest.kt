package ca.cstjean.pokeledger.ui.card

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.common.CardImageTags
import ca.cstjean.pokeledger.ui.common.FinishShineKey
import ca.cstjean.pokeledger.ui.common.FinishTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The finish on the card detail (P2A26E1-147): chosen before the addition, recognised by its badge, with a
 * shine of its own; and the photo of a copy.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class CardDetailFinishTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val eevee = card()
    private val holo = Possession("p1", eevee, Finish.HOLO, 2)

    private fun shine(finish: Finish) = SemanticsMatcher.expectValue(FinishShineKey, finish)

    private fun show(
        state: CardDetailUiState,
        actions: CardDetailActions = CardDetailActions(),
        photoState: CardPhotoUiState = CardPhotoUiState(),
        photoActions: CardPhotoActions = CardPhotoActions()
    ) {
        composeRule.setContent {
            PokeLedgerTheme {
                CardDetailScreen(
                    state,
                    actions,
                    photoState = photoState,
                    photoActions = photoActions
                )
            }
        }
    }

    @Test
    fun aCardOfTheCatalogue_isAddedInTheFinishChosen_whichShinesItsOwnWay() {
        var added: Pair<CatalogCard, Finish?>? = null
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, emptyList()),
                isLoading = false
            ),
            CardDetailActions(onAdd = { card, finish -> added = card to finish })
        )

        // Normal first: no shine on a normal card.
        composeRule.onNodeWithTag(CardDetailTags.IMAGE, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyNotDefined(FinishShineKey))
        composeRule.onNodeWithTag(CardDetailTags.viewFinish(Finish.REVERSE)).performClick()
        composeRule.onNodeWithTag(CardDetailTags.IMAGE, useUnmergedTree = true)
            .assert(shine(Finish.REVERSE))
        composeRule.onNodeWithTag(CardDetailTags.viewFinish(Finish.HOLO)).performClick()
        composeRule.onNodeWithTag(
            CardDetailTags.IMAGE,
            useUnmergedTree = true
        ).assert(shine(Finish.HOLO))
        composeRule.onNodeWithTag(CardImageTags.PLACEHOLDER, useUnmergedTree = true).assertExists()

        composeRule.onNodeWithTag(CardDetailTags.ADD).performScrollTo().performClick()
        assertEquals(eevee to Finish.HOLO, added)
    }

    @Test
    fun fromTheCollection_theDetailHasNoAddButton() {
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(holo)),
                isLoading = false
            ),
            CardDetailActions(onAdd = null)
        )

        composeRule.onAllNodesWithTag(CardDetailTags.ADD).assertCountEquals(0)
        composeRule.onNodeWithTag(CardDetailTags.BINDER).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aCopyOwned_hasItsBadge_itsShine_andItsPhotoMenu() {
        var chosen: Possession? = null
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(holo)),
                isLoading = false
            ),
            photoActions = CardPhotoActions(onChoose = { chosen = it })
        )

        // The finish owned is shown first, and its badge says it without colour.
        composeRule.onNodeWithTag(
            CardDetailTags.IMAGE,
            useUnmergedTree = true
        ).assert(shine(Finish.HOLO))
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithTag(FinishTags.badge(Finish.HOLO), useUnmergedTree = true)
            .performScrollTo()
        composeRule.onNodeWithText("Holo ×2", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.photo("p1")).performScrollTo().performClick()
        assertEquals(holo, chosen)
    }

    @Test
    fun thePhotoOfTheCopy_replacesThePicture() {
        val withPhoto = holo.copy(photoUrl = "https://photos.invalid/p1.jpg")
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(withPhoto)),
                isLoading = false
            )
        )

        // The big picture and the tile of the copy both show the photo of the copy.
        composeRule.onAllNodesWithTag(
            CardImageTags.PHOTO,
            useUnmergedTree = true
        ).assertCountEquals(2)
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithText("Ma photo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Changer la photo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun eachCopy_hasItsTile_withItsOwnPicture_andOneIsChosenForTheInventory() {
        val normal =
            Possession("p2", eevee, Finish.NORMAL, 1, photoUrl = "https://photos.invalid/p2.jpg")
        var shown: Possession? = null
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(normal, holo)),
                isLoading = false
            ),
            photoActions = CardPhotoActions(onShowInInventory = { shown = it })
        )

        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithText("Mes exemplaires").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.copy("p1")).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.copy("p2")).assertExists()
        composeRule.onNodeWithText("Image d'origine").performScrollTo().assertIsDisplayed()
        // Without a choice, the holo copy shows the card in the inventory (it shines most).
        composeRule.onNodeWithTag(CardDetailTags.cover("p1")).performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag(CardDetailTags.cover("p2")).performScrollTo().performClick()
        assertEquals(normal, shown)
    }

    @Test
    fun threeCopies_slideSideways_toShowTheThirdOne() {
        val normal = Possession("p2", eevee, Finish.NORMAL, 1)
        val reverse = Possession("p3", eevee, Finish.REVERSE, 1)
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(holo, normal, reverse)),
                isLoading = false
            )
        )

        composeRule.onNodeWithTag(CardDetailTags.COPIES).performScrollTo()
        composeRule.onNodeWithTag(CardDetailTags.copy("p1")).assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.copy("p3")).assertExists()
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performTouchInput { swipeLeft() }
        composeRule.onNodeWithTag(CardDetailTags.copy("p3")).assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.COPIES).performTouchInput { swipeRight() }
        composeRule.onNodeWithTag(CardDetailTags.copy("p1")).assertIsDisplayed()
    }

    @Test
    fun aSingleCopy_hasNoInventoryChoice() {
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(holo)),
                isLoading = false
            )
        )

        composeRule.onAllNodesWithTag(CardDetailTags.cover("p1")).assertCountEquals(0)
    }

    @Test
    fun thePhotoMenu_offersTheCameraTheGallery_andTheCatalogPictureBack() {
        val withPhoto = holo.copy(photoUrl = "https://photos.invalid/p1.jpg")
        val calls = mutableListOf<String>()
        show(
            CardDetailUiState(
                card = eevee,
                owned = OwnedCard(eevee, listOf(withPhoto)),
                isLoading = false
            ),
            photoState = CardPhotoUiState(choosing = withPhoto),
            photoActions = CardPhotoActions(
                onTakePhoto = { calls += "camera" },
                onChooseFromGallery = { calls += "gallery" },
                onRemovePhoto = { calls += "remove" },
                onDismiss = { calls += "cancel" }
            )
        )

        composeRule.onNodeWithText("Photo de ma carte (Holo)").assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailTags.PHOTO_CAMERA).performClick()
        composeRule.onNodeWithTag(CardDetailTags.PHOTO_GALLERY).performClick()
        composeRule.onNodeWithTag(CardDetailTags.PHOTO_REMOVE).performClick()
        composeRule.onNodeWithTag(CardDetailTags.PHOTO_CANCEL).performClick()
        assertEquals(listOf("camera", "gallery", "remove", "cancel"), calls)
    }

    @Test
    fun eachFailureOfAPhoto_hasAClearMessage() {
        val expected = mapOf<PhotoError, String>(
            PhotoError.PermissionDenied to "Accès à la caméra refusé",
            PhotoError.CameraUnavailable to "Aucune application de caméra",
            PhotoError.Unreadable to "Impossible de lire cette image",
            PhotoError.TooLarge to "Image trop volumineuse : 5 Mo au maximum.",
            PhotoError.UnsupportedType to "Format non pris en charge",
            PhotoError.NotFound to "plus dans votre collection",
            PhotoError.Request(RequestFailure.NETWORK) to "Impossible de joindre le serveur"
        )
        var shown by mutableStateOf<PhotoError>(PhotoError.TooLarge)
        var cleared = 0
        composeRule.setContent {
            PokeLedgerTheme {
                CardDetailScreen(
                    CardDetailUiState(
                        card = eevee,
                        owned = OwnedCard(eevee, listOf(holo)),
                        isLoading = false
                    ),
                    CardDetailActions(),
                    photoState = CardPhotoUiState(error = shown),
                    photoActions = CardPhotoActions(onClearMessage = { cleared++ })
                )
            }
        }

        expected.forEach { (error, text) ->
            shown = error
            composeRule.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText("Fermer").performScrollTo().performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun whileAPhotoIsSent_thenOnceItIs_theDetailSaysSo() {
        var state by mutableStateOf(CardPhotoUiState(sendingFor = "p1"))
        composeRule.setContent {
            PokeLedgerTheme {
                CardDetailScreen(
                    CardDetailUiState(
                        card = eevee,
                        owned = OwnedCard(eevee, listOf(holo)),
                        isLoading = false
                    ),
                    CardDetailActions(),
                    photoState = state
                )
            }
        }

        composeRule.onNodeWithTag(
            CardDetailTags.PHOTO_SENDING
        ).performScrollTo().assertIsDisplayed()
        state = CardPhotoUiState(outcome = PhotoOutcome.SENT)
        composeRule.onNodeWithText("Photo enregistrée : elle s'affiche dans votre collection.")
            .performScrollTo().assertIsDisplayed()
        state = CardPhotoUiState(outcome = PhotoOutcome.REMOVED)
        composeRule.onNodeWithText(
            "Photo retirée : votre collection montre de nouveau l'image d'origine."
        ).performScrollTo().assertIsDisplayed()
        state = CardPhotoUiState(outcome = PhotoOutcome.COVER)
        composeRule.onNodeWithText("Cet exemplaire s'affiche maintenant dans votre inventaire.")
            .performScrollTo().assertIsDisplayed()
    }
}

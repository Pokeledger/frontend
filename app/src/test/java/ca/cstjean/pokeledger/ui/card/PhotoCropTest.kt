package ca.cstjean.pokeledger.ui.card

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoCropTest {
    @get:Rule val compose = createComposeRule()

    private fun bitmap() = Bitmap.createBitmap(700, 700, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.RED)
        for (x in 350 until 700) for (y in 0 until 700) setPixel(x, y, Color.BLUE)
    }

    private fun upload(): PhotoUpload {
        val bytes = ByteArrayOutputStream()
        bitmap().compress(Bitmap.CompressFormat.PNG, 100, bytes)
        return PhotoUpload(bytes.toByteArray(), "image/png")
    }

    @Test
    fun theCrop_keepsTheCardRatio_andReachesBothImageEdges() {
        val source = bitmap()
        val left = PhotoCrop(2f, 0f, 0f).apply(source)
        val right = PhotoCrop(2f, 1f, 1f).apply(source)
        assertEquals(250, left.width)
        assertEquals(350, left.height)
        assertEquals(Color.RED, left.getPixel(0, 0))
        assertEquals(Color.BLUE, right.getPixel(right.width - 1, right.height - 1))
        assertEquals(
            1,
            PhotoCrop(4f).apply(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)).height
        )
        val portrait = PhotoCrop().apply(Bitmap.createBitmap(100, 400, Bitmap.Config.ARGB_8888))
        assertEquals(100, portrait.width)
        assertEquals(140, portrait.height)
    }

    @Test
    fun confirming_deliversOnlyTheChosenCrop_asAnUpload() {
        var result: PhotoRead? = null
        val picture = upload()
        compose.setContent { PokeLedgerTheme { PhotoCropDialog(picture, { result = it }, {}) } }
        compose.waitForIdle()
        compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        )[0].performSemanticsAction(SemanticsActions.SetProgress) {
            it(2f)
        }
        compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        )[1].performSemanticsAction(SemanticsActions.SetProgress) {
            it(1f)
        }
        compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        )[2].performSemanticsAction(SemanticsActions.SetProgress) {
            it(1f)
        }
        compose.waitForIdle()
        compose.onNodeWithText("Utiliser ce cadrage").performClick()
        compose.waitUntil(10000) { result != null }
        val saved = PhotoReader.forCropping((result as PhotoRead.Ready).upload)!!
        assertEquals(250, saved.width)
        assertEquals(350, saved.height)
        assertTrue(Color.blue(saved.getPixel(125, 175)) > 200)
    }

    @Test
    fun cancelling_doesNotDeliverAnyPhoto() {
        var cancelled = false
        var read: PhotoRead? = null
        val picture = upload()
        compose.setContent {
            PokeLedgerTheme {
                PhotoCropDialog(picture, { read = it }, {
                    cancelled =
                        true
                })
            }
        }
        compose.onNodeWithText("Annuler").performClick()
        assertTrue(cancelled)
        assertEquals(null, read)
    }

    @Test
    fun undecodablePhotos_reportAnError_beforeAnySave() {
        var result: PhotoRead? = null
        val picture = PhotoUpload(byteArrayOf(1, 2), "image/png")
        compose.setContent { PokeLedgerTheme { PhotoCropDialog(picture, { result = it }, {}) } }
        compose.waitUntil(10000) { result != null }
        assertEquals(PhotoRead.Refused(PhotoError.Unreadable), result)
        assertNotNull(PhotoReader.fromBitmap(bitmap(), 90))
        assertEquals(
            2048,
            PhotoReader.scaled(Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888)).width
        )
    }
}

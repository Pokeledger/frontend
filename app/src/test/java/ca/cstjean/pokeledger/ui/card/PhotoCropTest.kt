package ca.cstjean.pokeledger.ui.card

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntSize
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
    fun exifOrientationsPreserveTheCorrectPixelOrder() {
        val source = Bitmap.createBitmap(2, 3, Bitmap.Config.ARGB_8888)
        val colors =
            intArrayOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.CYAN, Color.MAGENTA)
        source.setPixels(colors, 0, 2, 0, 0, 2, 3)
        val expected = listOf(
            listOf(0, 1, 2, 3, 4, 5),
            listOf(1, 0, 3, 2, 5, 4),
            listOf(5, 4, 3, 2, 1, 0),
            listOf(4, 5, 2, 3, 0, 1),
            listOf(0, 2, 4, 1, 3, 5),
            listOf(4, 2, 0, 5, 3, 1),
            listOf(5, 3, 1, 4, 2, 0),
            listOf(1, 3, 5, 0, 2, 4)
        )
        expected.forEachIndexed { index, order ->
            val result = PhotoReader.orient(source, index + 1)
            assertEquals(if (index < 4) 2 else 3, result.width)
            val pixels = IntArray(6)
            result.getPixels(pixels, 0, result.width, 0, 0, result.width, result.height)
            assertEquals(order.map { colors[it] }, pixels.toList())
        }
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
    fun avatarCropIsSquare_andZoomCanSelectEitherSide() {
        val source = bitmap()
        val left = PhotoCrop(2f, 0f, 0f, ratio = 1f).apply(source)
        val right = PhotoCrop(2f, 1f, 1f, ratio = 1f).apply(source)
        assertEquals(350, left.width)
        assertEquals(left.width, left.height)
        assertEquals(Color.RED, left.getPixel(0, 0))
        assertEquals(Color.BLUE, right.getPixel(0, 0))
    }

    @Test
    fun confirming_deliversOnlyTheChosenCrop_asAnUpload() {
        var result: PhotoRead? = null
        val picture = upload()
        compose.setContent { PokeLedgerTheme { PhotoCropDialog(picture, { result = it }, {}) } }
        compose.waitForIdle()
        compose.waitUntil(10000) {
            compose.onAllNodes(hasCropActions()).fetchSemanticsNodes().isNotEmpty()
        }
        repeat(2) { cropAction("Agrandir") }
        repeat(2) { cropAction("Déplacer vers la droite") }
        repeat(2) { cropAction("Déplacer vers le bas") }
        compose.waitForIdle()
        compose.onNodeWithText("Utiliser ce cadrage").performClick()
        compose.waitUntil(10000) { result != null }
        val saved = PhotoReader.forCropping((result as PhotoRead.Ready).upload)!!
        assertEquals(250, saved.width)
        assertEquals(350, saved.height)
        assertTrue(Color.blue(saved.getPixel(125, 175)) > 200)
    }

    @Test
    fun aPinch_keepsThePointUnderTheFingers_andDragMovesThePhoto() {
        val size = IntSize(700, 700)
        val start = PhotoCrop(ratio = 1f)
        // Frame 350 px wide over a 700 px window: 0.5 screen px per photo px.
        val zoomed = start.transformed(size, 350f, Offset(0f, 0f), Offset.Zero, 2f)
        assertEquals(2f, zoomed.zoom)
        assertEquals(0f, zoomed.window(size).left)
        assertEquals(0f, zoomed.window(size).top)
        val dragged = zoomed.transformed(size, 350f, Offset(0f, 0f), Offset(-175f, 0f), 1f)
        assertEquals(175f, dragged.window(size).left)
        val clamped = dragged.transformed(size, 350f, Offset.Zero, Offset(-5000f, 0f), 1f)
        assertEquals(1f, clamped.x)
        assertEquals(
            PhotoCrop.MAX_ZOOM,
            start.transformed(size, 350f, Offset.Zero, Offset.Zero, 99f).zoom
        )
        assertEquals(1f, start.transformed(size, 350f, Offset.Zero, Offset.Zero, 0.1f).zoom)
        assertEquals(PhotoCrop(ratio = 1f), clamped.reset())
    }

    private fun hasCropActions() = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)

    private fun cropAction(label: String) {
        val actions = compose.onAllNodes(hasCropActions())[0].fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        compose.runOnIdle { actions.first { it.label == label }.action() }
        compose.waitForIdle()
    }

    @Test
    fun everyMove_staysInsideThePhoto_andResetCentresIt() {
        compose.setContent {
            PokeLedgerTheme { PhotoCropDialog(upload(), {}, {}, roundCrop = true) }
        }
        compose.waitUntil(10000) {
            compose.onAllNodes(hasCropActions()).fetchSemanticsNodes().isNotEmpty()
        }
        listOf("Agrandir", "Réduire", "Déplacer vers la gauche", "Déplacer vers le haut").forEach {
            cropAction(it)
        }
        compose.onNodeWithText("Réinitialiser").performClick()
        compose.onNodeWithText("Pincez pour zoomer", substring = true).assertExists()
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

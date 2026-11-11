package ca.cstjean.pokeledger.ui.card

import ca.cstjean.pokeledger.domain.inventory.PhotoError
import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the phone sends of a picture: as it is when the server accepts it (resizing needs a real phone). */
class PhotoReaderTest {
    @Test
    fun anAcceptedPicture_isSentAsItIs() {
        val bytes = byteArrayOf(1, 2, 3)

        val read = PhotoReader.prepare(bytes, "image/png") as PhotoRead.Ready

        assertArrayEquals(bytes, read.upload.bytes)
        assertEquals("image/png", read.upload.mimeType)
    }

    @Test
    fun anEmptyPicture_isUnreadable() {
        assertEquals(
            PhotoRead.Refused(PhotoError.Unreadable),
            PhotoReader.prepare(ByteArray(0), "image/png")
        )
    }

    @Test
    fun aHugeFile_isNeverReadWhole() {
        val huge = ByteArrayInputStream(ByteArray(1000))
        val small = ByteArrayInputStream(ByteArray(10) { it.toByte() })

        // One byte more than the limit: enough to know it is too large.
        assertEquals(101, PhotoReader.readAtMost(huge, 100).size)
        assertArrayEquals(ByteArray(10) { it.toByte() }, PhotoReader.readAtMost(small, 100))
    }
}

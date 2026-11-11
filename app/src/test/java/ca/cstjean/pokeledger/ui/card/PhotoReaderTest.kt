package ca.cstjean.pokeledger.ui.card

import ca.cstjean.pokeledger.domain.inventory.PhotoError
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
}

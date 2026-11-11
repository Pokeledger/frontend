package ca.cstjean.pokeledger.domain.scan

import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The photo of the last scan, kept in memory only (never written on the phone) so that the add flow can offer
 * it as the photo of the copy (P2A26E1-147). It is sent only if the user asks for it when confirming the card.
 * Each visit of the scan and each new picture forget the previous photo, so a photo is never offered for
 * another card or to another account; the addition that used it forgets it too. Lost with the process.
 */
@Singleton
class ScanPhotoHolder @Inject constructor() {
    private val current = MutableStateFlow<PhotoUpload?>(null)

    /** The photo, as it arrives: it is prepared while the text of the picture is read. */
    val photo: StateFlow<PhotoUpload?> = current.asStateFlow()

    fun keep(photo: PhotoUpload?) {
        current.value = photo
    }

    fun clear() {
        current.value = null
    }
}

package ca.cstjean.pokeledger.domain.scan

import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The photo of the last scan, kept in memory only (never written on the phone) so that the add flow can offer
 * it as the photo of the copy (P2A26E1-147). It is sent only if the user asks for it when confirming the card;
 * a new scan replaces it, and the addition that used it forgets it. Lost with the process, on purpose.
 */
@Singleton
class ScanPhotoHolder @Inject constructor() {
    @Volatile
    var photo: PhotoUpload? = null
        private set

    fun keep(photo: PhotoUpload?) {
        this.photo = photo
    }

    fun clear() {
        photo = null
    }
}

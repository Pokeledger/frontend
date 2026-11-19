package ca.cstjean.pokeledger.domain.auth

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** In-memory [SessionStore]; [writes] and [clears] count the calls. */
class FakeSessionStore(var saved: SavedSession? = null) : SessionStore {
    var writes = 0
    var clears = 0

    override fun read() = saved

    override fun write(saved: SavedSession) {
        writes++
        this.saved = saved
    }

    override fun clear() {
        clears++
        saved = null
    }
}

/** Clock moved by the test. */
class MutableClock(var now: Long = 1_000_000L) : Clock() {
    override fun getZone() = ZoneOffset.UTC

    override fun withZone(zone: ZoneId) = this

    override fun instant(): Instant = Instant.ofEpochMilli(now)
}

val testUser = SessionUser("3f6c", "Ash_Ketchum", UserRole.USER)

fun testSession(token: String = "token-1", expiresAt: String = "2027-01-30T12:00:00.000Z") =
    Session(token, expiresAt, testUser)

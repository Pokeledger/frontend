package ca.cstjean.pokeledger.data.common.mock

import android.content.SharedPreferences
import android.util.Log
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.history.remote.ImportSummaryDto
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/** Where the simulated server keeps its data between launches. */
interface MockStorage {
    fun read(): String?

    fun write(text: String)
}

/** Nothing survives the process: for tests. */
class InMemoryMockStorage(private var text: String? = null) : MockStorage {
    override fun read(): String? = text

    override fun write(text: String) {
        this.text = text
    }
}

/** A private preferences file of the debug app (backups are disabled for the whole app). */
class PreferencesMockStorage(private val preferences: SharedPreferences) : MockStorage {
    override fun read(): String? = preferences.getString(KEY, null)

    override fun write(text: String) {
        preferences.edit().putString(KEY, text).apply()
    }

    companion object {
        const val FILE_NAME = "pokeledger_mock_server"
        private const val KEY = "state"
    }
}

@Serializable
data class MockAccount(
    val id: String,
    val email: String,
    val username: String,
    val passwordHash: String,
    val role: String
) {
    fun matches(identifier: String) = email == identifier || username.lowercase() == identifier

    fun checks(password: String) = passwordHash == MockServer.hash(id, password)
}

@Serializable
data class StoredPossession(
    val id: String,
    val cardId: String,
    val finish: String,
    val quantity: Int,
    /** File name of the photo of this copy in the simulated photo store, if one was sent. */
    val photo: String? = null,
    /** The copy shown in the inventory for its card. */
    val cover: Boolean = false
)

@Serializable
data class StoredGoal(
    val id: String,
    val name: String,
    val kind: String,
    val setId: String?,
    val targets: List<TargetRequestDto>
)

/**
 * A simulated import preview: the copies to add per `cardId|finish`, the quantities read at the preview (to
 * detect a change before the confirmation), and the result once confirmed.
 */
@Serializable
data class StoredImport(
    val id: String,
    val revision: Int,
    val expiresAtMillis: Long,
    val additions: Map<String, Int>,
    val existing: Map<String, Int>,
    val ignored: Int,
    val result: ImportSummaryDto? = null
)

/** What Core main does not keep of a binder (see [MockUserData.binderMeta]). */
@Serializable
data class StoredBinderMeta(val color: String? = null, val revision: Int = 0)

/** A possession placed in a binder; the order of the entries of a binder is the personal order. */
@Serializable
data class StoredBinderEntry(val id: String, val possessionId: String)

@Serializable
data class StoredBinder(
    val id: String,
    val name: String,
    val entries: List<StoredBinderEntry> = emptyList(),
    /** `#RRGGBB` of the palette, or null for the default colour. */
    val color: String? = null,
    val revision: Int = 0
)

/**
 * One event of the history (docs/api/history.md). Kept with the card id only: the name is read from the
 * catalog when the event is shown. [id] grows with each event of the account.
 */
@Serializable
data class StoredHistoryEvent(
    val id: Int,
    val type: String,
    val occurredAtMillis: Long,
    val cardId: String? = null,
    val finish: String? = null,
    val previousFinish: String? = null,
    val quantityDelta: Int? = null,
    val summary: ImportSummaryDto? = null,
    val scanned: Boolean? = null
)

/** What one account owns on the simulated server. */
@Serializable
data class MockUserData(
    val possessions: MutableList<StoredPossession> = mutableListOf(),
    val localCards: MutableList<CatalogCardDto> = mutableListOf(),
    @Transient val remoteCards: MutableMap<String, CatalogCardDto> = mutableMapOf(),
    @Transient var remoteCatalog: Boolean = false,
    val goals: MutableList<StoredGoal> = mutableListOf(),
    val binders: MutableList<StoredBinder> = mutableListOf(),
    val history: MutableList<StoredHistoryEvent> = mutableListOf(),
    /** Makes the history of this account fail like `offline`, `servererror` or `toomany`; null: it works. */
    val historyScenario: String? = null,
    /**
     * Colour and revision of the binders of Core main, which keeps neither yet: simulated on this phone
     * by CoreV1BindersApi, keyed by binder id.
     */
    val binderMeta: MutableMap<String, StoredBinderMeta> = mutableMapOf(),
    /** Import previews of the account, by id; a confirmed one keeps its result for a replay. */
    val imports: MutableMap<String, StoredImport> = mutableMapOf()
) {
    /**
     * Records a validated movement (RM-HIS-01), in the same step as the change it describes, so a refused
     * operation leaves no event (RM-HIS-03).
     */
    @Suppress("LongParameterList") // One argument per fact of the event; callers name them.
    fun record(
        type: String,
        cardId: String,
        finish: String,
        quantityDelta: Int,
        previousFinish: String? = null,
        at: Long = System.currentTimeMillis(),
        scanned: Boolean? = null
    ) {
        history += StoredHistoryEvent(
            id = nextEventId(),
            type = type,
            occurredAtMillis = at,
            cardId = cardId,
            finish = finish,
            previousFinish = previousFinish,
            quantityDelta = quantityDelta,
            scanned = scanned
        )
    }

    /** Records the single event of a confirmed import (RM-HIS-02), however many cards it holds. */
    fun recordImport(summary: ImportSummaryDto, at: Long = System.currentTimeMillis()) {
        history += StoredHistoryEvent(nextEventId(), "import", at, summary = summary)
    }

    private fun nextEventId() = (history.maxOfOrNull { it.id } ?: 0) + 1

    /**
     * Removes a possession whole and its places in binders (RM-INV-09). The goals and wishlist are not
     * touched. False when the account has no such possession.
     */
    fun removePossession(id: String): Boolean {
        if (!possessions.removeAll { it.id == id }) return false
        binders.replaceAll { binder ->
            binder.copy(entries = binder.entries.filterNot { it.possessionId == id })
        }
        return true
    }

    /**
     * A possession merged into another (same card, finish changed): its places in binders move to the
     * one kept, and a binder that already held both keeps a single place, so nothing is doubled (RM-BND-04).
     */
    fun foldPossession(from: String, into: String) {
        binders.replaceAll { binder ->
            val holdsTarget = binder.entries.any { it.possessionId == into }
            var kept = holdsTarget
            binder.copy(
                entries = binder.entries.mapNotNull { entry ->
                    when {
                        entry.possessionId != from -> entry

                        kept -> null

                        else -> {
                            kept = true
                            entry.copy(possessionId = into)
                        }
                    }
                }
            )
        }
    }
}

@Serializable
data class StoredRecovery(val codeHash: String, val requestedAt: Long, val attempts: Int = 0) {
    override fun toString() = "StoredRecovery(***)"
}

@Serializable
data class MockState(
    val accounts: MutableList<MockAccount> = mutableListOf(),
    /** Open sessions: token to account id. */
    val sessions: MutableMap<String, String> = mutableMapOf(),
    val users: MutableMap<String, MockUserData> = mutableMapOf(),
    val recoveries: MutableMap<String, StoredRecovery> = mutableMapOf(),
    /** Profiles, friends and trades, shared between accounts (MockSocial.kt). */
    val social: MockSocialState = MockSocialState()
) {
    fun dataOf(userId: String): MockUserData = users.getOrPut(userId) { MockUserData() }
}

/**
 * State shared by the simulated Auth and Core services, so that they answer like one backend: an account
 * created by sign-up can sign in after the app restarts, its session is still accepted, and each account
 * has its own inventory and goals. Saved in [storage] after every change; the first launch starts from
 * [MockSeed]. Debug builds only (the `pokeledger.mock.*` switches); delete with the mocks.
 */
@Singleton
class MockServer(
    private val json: Json,
    private val storage: MockStorage,
    private val identities: MockIdentitySource,
    private val seed: () -> MockState = MockSeed::initialState
) {
    @Inject
    constructor(json: Json, storage: MockStorage, identities: MockIdentitySource) :
        this(json, storage, identities, MockSeed::initialState)

    private val mutex = Mutex()
    private var loaded: MockState? = null

    /** Runs [block] on the whole state, then saves it. */
    suspend fun <T> transaction(block: (MockState) -> T): T = withState(persist = true, block)

    private suspend fun <T> withState(persist: Boolean, block: (MockState) -> T): T =
        mutex.withLock {
            val state = loaded ?: load().also { loaded = it }
            val result = block(state)
            if (persist) storage.write(json.encodeToString(MockState.serializer(), state))
            result
        }

    /**
     * Runs [block] on the data of the signed-in account, or returns null when the request carries no
     * open session: the caller answers `401`, like Core. With real Auth, the session manager supplies
     * the account id; its mock data stays separate from simulated Auth accounts, even with the same id.
     */
    fun currentIdentity(): MockIdentity? = identities.current()

    suspend fun <T> asUser(
        identity: MockIdentity? = identities.current(),
        persist: Boolean = true,
        block: (MockUserData) -> T
    ): T? = withState(persist) { state ->
        val userId = when (identity) {
            is MockIdentity.Simulated -> state.sessions[identity.token]
            is MockIdentity.Remote -> "remote:${identity.userId}"
            null -> null
        }
        userId?.let { block(state.dataOf(it)) }
    }

    // Data that cannot be read starts over from the seed instead of crashing the debug app.
    private fun load(): MockState {
        val text = storage.read() ?: return seed()
        return try {
            json.decodeFromString(MockState.serializer(), text).also { state ->
                val withoutSocial = state.social.profiles.isEmpty()
                if (withoutSocial) MockSocialSeed.addTo(state)
                // Discard the old persisted server projections, retaining goals, photos and mock accounts.
                if (withoutSocial || text.contains("\"remoteCards\"")) {
                    storage.write(json.encodeToString(MockState.serializer(), state))
                }
            }
        } catch (_: SerializationException) {
            Log.w(TAG, "Simulated server data discarded")
            seed()
        } catch (_: IllegalArgumentException) {
            Log.w(TAG, "Simulated server data discarded")
            seed()
        }
    }

    companion object {
        private const val TAG = "MockServer"

        /** The password is never kept as typed, even in the mock: the user may type a real one. */
        fun hash(salt: String, password: String): String = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$password".encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}

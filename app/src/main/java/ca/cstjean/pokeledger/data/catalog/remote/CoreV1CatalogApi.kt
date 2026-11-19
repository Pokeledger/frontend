package ca.cstjean.pokeledger.data.catalog.remote

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.common.coreV1Response
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.requiredBody
import ca.cstjean.pokeledger.domain.catalog.sameCollectorNumber
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

/** v0.1.0 has cards, but no sets/Pokémon lists or catalog finish filter. */
class CoreV1CatalogApi(
    private val remote: CatalogApi,
    private val pending: CatalogApi,
    private val server: MockServer,
    private val nanoTime: () -> Long = System::nanoTime
) : CatalogApi by pending {
    private val snapshotLock = Mutex()
    private val scanLock = Mutex()
    private var scanSnapshot: ScanSnapshot? = null

    @Volatile private var snapshot: Snapshot? = null
    private val snapshotGeneration = AtomicLong()

    /** Generation of complete catalogue reads, including forced refreshes. */
    val revision: Long get() = snapshotGeneration.get()

    fun invalidateSnapshot() {
        snapshotGeneration.incrementAndGet()
    }

    override suspend fun cards(
        name: String?,
        setId: String?,
        rarity: String?,
        supertype: String?,
        number: String?,
        nationalPokedexNumber: Int?,
        finish: String?,
        page: Int,
        pageSize: Int,
        secret: Boolean?,
        type: String?,
        sort: String?
    ): Response<CatalogPageDto> {
        // Core main filters secret and type itself; finish, the normalized number and the name order are not
        // on main yet and are applied here on complete reads.
        if (finish == null && number == null && sort == null) {
            return coreV1Response {
                remote.cards(
                    name, setId, rarity, supertype, number, nationalPokedexNumber, null,
                    page, pageSize,
                    secret, type
                ).requiredBody().withoutUnreliablePrintedTotal()
            }
        }
        return coreV1Response {
            val identity = server.currentIdentity()
            val unfiltered =
                listOf(name, setId, rarity, supertype, nationalPokedexNumber, secret, type).all {
                    it == null
                }
            val candidates = if (unfiltered) {
                allCards()
            } else {
                readCatalogPages(isCurrent = {
                    server.currentIdentity() == identity
                }) { next ->
                    remote.cards(
                        name, setId, rarity, supertype, null, nationalPokedexNumber,
                        null, next, PAGE_SIZE, secret, type
                    ).requiredBody().withoutUnreliablePrintedTotal()
                }
            }
            val filtered = candidates.filter { card ->
                (finish == null || finish in card.availableFinishes) &&
                    (number == null || sameCollectorNumber(number, card.number))
            }
            val matches = if (sort == "name_asc") {
                filtered.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
            } else {
                filtered
            }
            CatalogPageDto(
                matches.drop((page - 1) * pageSize).take(pageSize),
                page,
                pageSize,
                matches.size
            )
        }
    }

    override suspend fun card(cardId: String): Response<CatalogCardDto> = coreV1Response {
        remote.card(cardId).requiredBody().withoutUnreliablePrintedTotal()
    }

    suspend fun allCards(rememberForMocks: Boolean = false): List<CatalogCardDto> =
        snapshotLock.withLock {
            val identity = server.currentIdentity()
            val version = snapshotGeneration.get()
            // Share a short-lived in-memory projection across sets/Pokémon/scan readers. Never serve
            // it after a session change, persist it as an offline catalog or cache an incomplete read.
            val known = snapshot?.takeIf {
                !rememberForMocks && it.identity == identity && it.version == version &&
                    nanoTime() - it.loadedAt < SNAPSHOT_NANOS
            }
            if (known != null) return@withLock known.cards
            val cards = readCatalogPages(isCurrent = {
                server.currentIdentity() == identity
            }) { page ->
                remote.cards(
                    page = page,
                    pageSize = PAGE_SIZE
                ).requiredBody().withoutUnreliablePrintedTotal()
            }
            snapshot = Snapshot(identity, cards, nanoTime(), version)
            if (rememberForMocks) {
                server.asUser(identity, persist = false) { data ->
                    data.remoteCatalog = true
                    data.remoteCards.clear()
                    data.remoteCards.putAll(cards.associateBy { it.id })
                }
            }
            cards
        }

    /** Only goal references are needed, not another complete catalogue download for each goal. */
    suspend fun metadataForGoals(cardIds: Set<String>, setIds: Set<String>): List<CatalogCardDto> {
        val identity = server.currentIdentity()
        val known = snapshot?.takeIf {
            it.identity == identity && it.version == revision &&
                nanoTime() - it.loadedAt < SNAPSHOT_NANOS
        }
        val cards = if (known != null) {
            known.cards.filter { it.id in cardIds || it.setId in setIds }.toMutableList()
        } else {
            val found = mutableListOf<CatalogCardDto>()
            for (setId in setIds) {
                found += readCatalogPages({ server.currentIdentity() == identity }) { page ->
                    remote.cards(
                        setId = setId,
                        page = page,
                        pageSize = PAGE_SIZE
                    ).requiredBody().withoutUnreliablePrintedTotal()
                }
            }
            found
        }
        val foundIds = cards.map { it.id }.toSet()
        for (window in (cardIds - foundIds).chunked(GOAL_READS)) {
            cards += kotlinx.coroutines.coroutineScope {
                window.map { id ->
                    async { remote.card(id).requiredBody().withoutUnreliablePrintedTotal() }
                }.awaitAll()
            }
        }
        if (server.currentIdentity() !=
            identity
        ) {
            throw CancellationException("Session changed")
        }
        return cards.distinctBy { it.id }
    }

    // Main has no /sets: the extensions are derived from the cards, without dates (sorted by name), filtered
    // by name here. An extension without card cannot appear this way (docs/integration/backend-integration.md).
    override suspend fun sets(name: String?, sort: String?): Response<CardSetListDto> =
        coreV1Response {
            val sets = allCards().filter { it.setId != null && it.setName != null }
                .distinctBy {
                    it.setId
                }.map {
                    CardSetDto(
                        requireNotNull(it.setId),
                        requireNotNull(it.setName),
                        it.printedTotal
                    )
                }
                .filter { name == null || it.name.contains(name.trim(), ignoreCase = true) }
                .sortedBy { it.name.lowercase() }
            CardSetListDto(sets)
        }

    override suspend fun pokemon(
        name: String?,
        nationalPokedexNumber: Int?
    ): Response<PokemonListDto> = coreV1Response {
        // Card names are not species names (ex, V, multi-Pokémon cards...). The released
        // contract provides only national numbers, so no species name is invented.
        PokemonListDto(
            allCards().flatMap { it.nationalPokedexNumbers }.distinct().sorted()
                .filter { nationalPokedexNumber == null || it == nationalPokedexNumber }
                // No species name is known here: a name filter cannot match anything honestly.
                .filter { name == null }
                .map {
                    PokemonDto(it, "#$it")
                }
        )
    }

    /**
     * Core answers the scan itself (`GET /catalog/cards/match`). With `pokeledger.mock.scan`, the mock ranks the
     * cards of the connected catalog instead, with everything the OCR read.
     */
    @Suppress("ReturnCount") // Delegation and invalid OCR keys are early exits.
    override suspend fun matchCards(
        name: String?,
        collectorNumber: String?,
        pokedexNumber: Int?,
        page: Int,
        pageSize: Int
    ): Response<CatalogPageDto> {
        val simulated = pending as? MockCatalogApi
            ?: return coreMatch(name, collectorNumber, pokedexNumber, page, pageSize)
        val body = MatchRequestDto(name, collectorNumber, pokedexNumber)
        if (name.isNullOrBlank() && collectorNumber == null && pokedexNumber == null) {
            return simulated.matchCards(name, collectorNumber, pokedexNumber, page, pageSize)
        }
        return coreV1Response {
            simulated.matchFromCards(body, page, pageSize, scanCandidates(body))
        }
    }

    /**
     * Core takes only `number/total` in digits and a Pokédex number from 1 to 1500 (400 otherwise): a reading
     * outside that (TG12/TG30, SV001/SV122…) is left out rather than failing the whole scan. Nothing left to
     * look for is an empty page, as Core would answer, without a request.
     */
    private suspend fun coreMatch(
        name: String?,
        collectorNumber: String?,
        pokedexNumber: Int?,
        page: Int,
        pageSize: Int
    ): Response<CatalogPageDto> {
        val wanted = name?.trim()?.ifEmpty { null }
        val number = collectorNumber?.filterNot { it.isWhitespace() }
            ?.takeIf { CORE_COLLECTOR_NUMBER.matches(it) }
        val dex = pokedexNumber?.takeIf { it in CORE_POKEDEX_NUMBERS }
        if (wanted == null && number == null && dex == null) {
            return Response.success(CatalogPageDto(emptyList(), page, pageSize, 0))
        }
        return coreV1Response {
            remote.matchCards(wanted, number, dex, page, pageSize)
                .requiredBody().withoutUnreliablePrintedTotal()
        }
    }

    /** Rank name and collector-number candidates, without transferring the whole catalog. */
    private suspend fun scanCandidates(body: MatchRequestDto): List<CatalogCardDto> =
        scanLock.withLock {
            val identity = server.currentIdentity()
            val version = revision
            fun Snapshot.current() = this.identity == identity && this.version == version &&
                nanoTime() - loadedAt < SNAPSHOT_NANOS
            snapshot?.takeIf { it.current() }?.let { return@withLock it.cards }
            scanSnapshot?.takeIf { it.request == body && it.snapshot.current() }
                ?.let { return@withLock it.snapshot.cards }
            val cards = mutableListOf<CatalogCardDto>()
            val names = body.name.orEmpty().trim().split(Regex("\\s+"))
                .filter { it.isNotBlank() }.distinctBy { it.lowercase() }
            val queries = names.map { it to null } +
                listOfNotNull(body.pokedexNumber?.let { null to it })
            for ((name, dex) in queries) {
                cards += readCatalogPages({ server.currentIdentity() == identity }) { page ->
                    remote.cards(
                        name = name,
                        nationalPokedexNumber = dex,
                        page = page,
                        pageSize = PAGE_SIZE
                    ).requiredBody().withoutUnreliablePrintedTotal()
                }
            }
            // Core main compares the number as stored: "025" and "25" are both asked for.
            for (number in printedNumberForms(body.collectorNumber)) {
                cards += readCatalogPages({ server.currentIdentity() == identity }) { page ->
                    remote.cards(
                        number = number,
                        page = page,
                        pageSize = PAGE_SIZE
                    ).requiredBody().withoutUnreliablePrintedTotal()
                }
            }
            val complete = cards.distinctBy { it.id }
            scanSnapshot = ScanSnapshot(body, Snapshot(identity, complete, nanoTime(), version))
            complete
        }

    private companion object {
        const val GOAL_READS = 4
        const val PAGE_SIZE = 100
        const val SNAPSHOT_NANOS = 30_000_000_000L
        val CORE_COLLECTOR_NUMBER = Regex("""\d+/\d+""")
        val CORE_POKEDEX_NUMBERS = 1..1500
    }

    private data class ScanSnapshot(val request: MatchRequestDto, val snapshot: Snapshot)

    private data class Snapshot(
        val identity: MockIdentity?,
        val cards: List<CatalogCardDto>,
        val loadedAt: Long,
        val version: Long
    )
}

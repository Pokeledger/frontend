package ca.cstjean.pokeledger.ui.addcard

import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardResult
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.MatchQuery
import ca.cstjean.pokeledger.domain.catalog.PokemonResult
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.SetsResult
import ca.cstjean.pokeledger.domain.catalog.VerifyResult
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.CardPhotoRepository
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.CreateCardResult
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.PhotoResult
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
import ca.cstjean.pokeledger.domain.inventory.SummaryResult
import kotlinx.coroutines.CompletableDeferred

fun card(
    id: String = "eevee",
    name: String = "Eevee",
    finishes: List<Finish> = Finish.entries,
    isLocal: Boolean = false
) = CatalogCard(
    id = id,
    name = name,
    collectorNumber = "133/165",
    setName = if (isLocal) null else "151",
    category = CardCategory.POKEMON,
    rarity = "Common",
    availableFinishes = finishes,
    isLocal = isLocal
)

/**
 * An answer the test releases by hand, to observe the loading state. Only the next call waits; later
 * calls answer at once.
 */
class Hold<T> {
    private var next: CompletableDeferred<T>? = null
    private var held: CompletableDeferred<T>? = null

    fun arm() {
        next = CompletableDeferred<T>().also { held = it }
    }

    fun release(value: T) {
        held?.complete(value)
    }

    suspend fun awaitOr(default: () -> T): T {
        val waiting = next
        next = null
        return waiting?.await() ?: default()
    }
}

class FakeCatalogRepository : CatalogRepository {
    val searches = mutableListOf<Pair<String, Int>>()
    val queries = mutableListOf<Pair<CardQuery, Int>>()
    val verified = mutableListOf<LocalCardDraft>()
    val matched = mutableListOf<Pair<MatchQuery, Int>>()
    var matchResult: SearchResult = SearchResult.Success(PagedResult(emptyList(), 1, 0))
    private val matchHold = Hold<SearchResult>()
    val cardCalls = mutableListOf<String>()
    var searchResult: SearchResult = SearchResult.Success(PagedResult(listOf(card()), 1, 1))
    var verifyResult: VerifyResult = VerifyResult.Absent("v1")
    var cardResult: CardResult = CardResult.Success(card())
    var setsResult: SetsResult = SetsResult.Success(
        listOf(CardSet("sv3pt5", "151"), CardSet("old", "Old Set", supported = false))
    )
    var setsCalls = 0
        private set
    private val searchHold = Hold<SearchResult>()
    private val verifyHold = Hold<VerifyResult>()

    fun holdSearch() = searchHold.arm()

    fun answerSearch(result: SearchResult) = searchHold.release(result)

    fun holdMatch() = matchHold.arm()

    fun answerMatch(result: SearchResult) = matchHold.release(result)

    fun holdVerify() = verifyHold.arm()

    fun answerVerify(result: VerifyResult) = verifyHold.release(result)

    override suspend fun browse(query: CardQuery, page: Int): SearchResult {
        searches += query.text to page
        queries += query to page
        return searchHold.awaitOr { searchResult }
    }

    override suspend fun match(query: MatchQuery, page: Int): SearchResult {
        matched += query to page
        return matchHold.awaitOr { matchResult }
    }

    override suspend fun card(id: String): CardResult {
        cardCalls += id
        return cardResult
    }

    override suspend fun sets(): SetsResult {
        setsCalls++
        return setsResult
    }

    override suspend fun verify(draft: LocalCardDraft): VerifyResult {
        verified += draft
        return verifyHold.awaitOr { verifyResult }
    }

    var pokemonResult: PokemonResult = PokemonResult.Success(
        listOf(PokemonSpecies(25, "Pikachu"), PokemonSpecies(133, "Eevee"))
    )
    var pokemonCalls = 0
        private set

    override suspend fun pokemon(): PokemonResult {
        pokemonCalls++
        return pokemonResult
    }
}

/** Photos of copies: records each call and answers [result] (the possession is echoed back by default). */
class FakeCardPhotoRepository : CardPhotoRepository {
    val uploads = mutableListOf<Pair<String, PhotoUpload>>()
    val removals = mutableListOf<String>()
    var result: ((String, String?) -> PhotoResult)? = null
    private val hold = Hold<PhotoResult>()

    fun hold() = hold.arm()

    fun answer(value: PhotoResult) = hold.release(value)

    override suspend fun upload(possessionId: String, photo: PhotoUpload): PhotoResult {
        uploads += possessionId to photo
        return hold.awaitOr { answerFor(possessionId, "https://photos.test/$possessionId.jpg") }
    }

    override suspend fun remove(possessionId: String): PhotoResult {
        removals += possessionId
        return hold.awaitOr { answerFor(possessionId, null) }
    }

    val covers = mutableListOf<String>()

    override suspend fun setCover(possessionId: String): PhotoResult {
        covers += possessionId
        return hold.awaitOr {
            result?.invoke(possessionId, null)
                ?: PhotoResult.Success(
                    Possession(possessionId, card(), Finish.NORMAL, 1, isCover = true)
                )
        }
    }

    private fun answerFor(id: String, url: String?): PhotoResult = result?.invoke(id, url)
        ?: PhotoResult.Success(Possession(id, card(), Finish.NORMAL, 1, photoUrl = url))
}

class FakeInventoryRepository : InventoryRepository {
    data class Addition(val cardId: String, val finish: Finish, val quantity: Int)

    val additions = mutableListOf<Addition>()
    val created = mutableListOf<Pair<LocalCardDraft, String>>()
    val changes = mutableListOf<Pair<String, Finish>>()
    val listCalls = mutableListOf<Int>()
    val filters = mutableListOf<InventoryFilter>()
    val shelfCalls = mutableListOf<Int>()
    val shelfFilters = mutableListOf<InventoryFilter>()
    var shelvesResult: ShelvesResult = ShelvesResult.Success(PagedResult(emptyList(), 1, 0))
    private val shelvesHold = Hold<ShelvesResult>()
    val updates = mutableListOf<Triple<String, Finish, Int>>()
    val removals = mutableListOf<String>()
    var removeResult: RemoveResult = RemoveResult.Success
    private val removeHold = Hold<RemoveResult>()
    var listResult: InventoryResult = InventoryResult.Success(PagedResult(emptyList(), 1, 0))
    var addResult: AddResult? = null
    var createResult: CreateCardResult = CreateCardResult.Created(
        card("local", "Mine", isLocal = true)
    )
    var changeResult: ChangeFinishResult = ChangeFinishResult.NotFound
    private val addHold = Hold<AddResult>()
    private val changeHold = Hold<ChangeFinishResult>()
    private val listHold = Hold<InventoryResult>()

    fun holdAdd() = addHold.arm()

    fun answerAdd(result: AddResult) = addHold.release(result)

    fun holdChange() = changeHold.arm()

    fun answerChange(result: ChangeFinishResult) = changeHold.release(result)

    fun holdShelves() = shelvesHold.arm()

    fun answerShelves(result: ShelvesResult) = shelvesHold.release(result)

    fun holdList() = listHold.arm()

    fun answerList(result: InventoryResult) = listHold.release(result)

    val summaryFilters = mutableListOf<InventoryFilter>()
    var summaryResult: SummaryResult = SummaryResult.Success(CollectionSummary(0, 0, 0))
    private val summaryHold = Hold<SummaryResult>()

    fun holdSummary() = summaryHold.arm()

    fun answerSummary(result: SummaryResult) = summaryHold.release(result)

    fun holdRemove() = removeHold.arm()

    fun answerRemove(result: RemoveResult) = removeHold.release(result)

    override suspend fun sets(page: Int, filter: InventoryFilter): ShelvesResult {
        shelfCalls += page
        shelfFilters += filter
        return shelvesHold.awaitOr { shelvesResult }
    }

    val pageSizes = mutableListOf<Int>()

    override suspend fun list(page: Int, filter: InventoryFilter, pageSize: Int): InventoryResult {
        listCalls += page
        pageSizes += pageSize
        filters += filter
        return listHold.awaitOr { listResult }
    }

    override suspend fun summary(filter: InventoryFilter): SummaryResult {
        summaryFilters += filter
        return summaryHold.awaitOr { summaryResult }
    }

    override suspend fun add(cardId: String, finish: Finish, quantity: Int): AddResult {
        additions += Addition(cardId, finish, quantity)
        return addHold.awaitOr { checkNotNull(addResult) }
    }

    override suspend fun createLocalCard(
        draft: LocalCardDraft,
        verificationId: String
    ): CreateCardResult {
        created += draft to verificationId
        return createResult
    }

    override suspend fun changeFinish(possessionId: String, finish: Finish): ChangeFinishResult {
        changes += possessionId to finish
        return changeHold.awaitOr { changeResult }
    }

    override suspend fun update(
        possessionId: String,
        finish: Finish,
        quantity: Int
    ): ChangeFinishResult {
        updates += Triple(possessionId, finish, quantity)
        return changeFinish(possessionId, finish)
    }

    override suspend fun remove(possessionId: String): RemoveResult {
        removals += possessionId
        return removeHold.awaitOr { removeResult }
    }
}

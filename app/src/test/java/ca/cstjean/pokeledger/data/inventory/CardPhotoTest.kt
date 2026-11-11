package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.mock.DirectoryMockPhotoFiles
import ca.cstjean.pokeledger.data.inventory.mock.InMemoryMockPhotoFiles
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotoInterceptor
import ca.cstjean.pokeledger.data.inventory.mock.MockPhotos
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoResult
import ca.cstjean.pokeledger.domain.inventory.PhotoRules
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create

/**
 * The photo of a copy (P2A26E1-147): the proposed contract (`PUT` and `DELETE /collection/items/{id}/photo`),
 * the simulated server and its photo store, and the errors the user sees.
 */
class CardPhotoTest {
    private val test = TestServer(TestServer::emptySeed)
    private val files = InMemoryMockPhotoFiles()
    private val mock = MockInventoryApi(test.json, test.server, latencyMillis = 0, photos = files)
    private val changes = InventoryChanges()
    private val photos = CardPhotoRepositoryImpl(mock, ApiCaller(test.json), changes)
    private val inventory = InventoryRepositoryImpl(mock, ApiCaller(test.json), changes)
    private val http = CoreHttpTestSupport()
    private val jpeg = PhotoUpload(byteArrayOf(1, 2, 3), "image/jpeg")

    @After
    fun tearDown() = http.close()

    private suspend fun owned(): String {
        test.signIn()
        return mock.addItem(AddItemRequestDto("sv3pt5-133", "holo", 1)).body()!!.id
    }

    @Test
    fun aPhotoSent_replacesThePicture_isListed_andIsServedToTheImageLoader() = runTest {
        val id = owned()
        val before = changes.version

        val sent = photos.upload(id, jpeg) as PhotoResult.Success

        val url = checkNotNull(sent.possession.photoUrl)
        assertTrue(url.startsWith("https://${MockPhotos.HOST}/"))
        assertTrue(changes.version > before)
        val listed = inventory.list(1, InventoryFilter()) as InventoryResult.Success
        assertEquals(url, listed.possessions.items.single().photoUrl)
        val client = OkHttpClient.Builder().addInterceptor(MockPhotoInterceptor(files)).build()
        client.newCall(Request.Builder().url(url).build()).execute().use {
            assertEquals(200, it.code)
            assertEquals("image/jpeg", it.body.contentType().toString())
            assertArrayEquals(jpeg.bytes, it.body.bytes())
        }
        client.newCall(Request.Builder().url("https://${MockPhotos.HOST}/nope.jpg").build())
            .execute().use { assertEquals(404, it.code) }
    }

    @Test
    fun aNewPhoto_replacesTheOldFile_andRemovingIt_bringsTheCatalogPictureBack() = runTest {
        val id = owned()
        val first = (photos.upload(id, jpeg) as PhotoResult.Success).possession.photoUrl!!
        val second = (
            photos.upload(id, PhotoUpload(byteArrayOf(9), "image/png")) as PhotoResult.Success
            ).possession.photoUrl!!

        assertTrue(second != first && second.endsWith(".png"))
        assertNull(files.read(first.substringAfterLast('/')))

        val removed = photos.remove(id) as PhotoResult.Success
        assertNull(removed.possession.photoUrl)
        assertNull(files.read(second.substringAfterLast('/')))
    }

    @Test
    fun removingTheCopy_orMergingItIntoAnotherFinish_removesItsPhoto() = runTest {
        val id = owned()
        val removedUrl = (photos.upload(id, jpeg) as PhotoResult.Success).possession.photoUrl!!
        mock.removeItem(id)
        assertNull(files.read(removedUrl.substringAfterLast('/')))

        val holo = mock.addItem(AddItemRequestDto("sv3pt5-133", "holo", 1)).body()!!.id
        mock.addItem(AddItemRequestDto("sv3pt5-133", "normal", 1))
        val mergedUrl = (photos.upload(holo, jpeg) as PhotoResult.Success).possession.photoUrl!!
        mock.changeFinish(holo, ChangeFinishRequestDto("normal"))
        assertNull(files.read(mergedUrl.substringAfterLast('/')))
    }

    @Test
    fun oneCopyPerCard_isShownInTheInventory_andAMergeKeepsTheChoice() = runTest {
        val holo = owned()
        val normal = mock.addItem(AddItemRequestDto("sv3pt5-133", "normal", 1)).body()!!.id
        mock.addItem(AddItemRequestDto("sv3pt5-25", "normal", 1))

        assertTrue((photos.setCover(holo) as PhotoResult.Success).possession.isCover)
        assertTrue((photos.setCover(normal) as PhotoResult.Success).possession.isCover)

        val listed = (
            inventory.list(
                1,
                InventoryFilter()
            ) as InventoryResult.Success
            ).possessions.items
        assertEquals(listOf(normal), listed.filter { it.isCover }.map { it.id })
        mock.changeFinish(normal, ChangeFinishRequestDto("holo"))
        val merged = (
            inventory.list(
                1,
                InventoryFilter()
            ) as InventoryResult.Success
            ).possessions.items
        assertEquals(listOf(holo), merged.filter { it.isCover }.map { it.id })
        assertEquals(PhotoResult.Failed(PhotoError.NotFound), photos.setCover("missing"))
    }

    @Test
    fun aPictureTheServerWouldRefuse_isNotSent() = runTest {
        val id = owned()
        val big = PhotoUpload(ByteArray((PhotoRules.MAX_BYTES + 1).toInt()), "image/jpeg")

        assertEquals(PhotoResult.Failed(PhotoError.TooLarge), photos.upload(id, big))
        assertEquals(
            PhotoResult.Failed(PhotoError.UnsupportedType),
            photos.upload(id, PhotoUpload(byteArrayOf(1), "image/gif"))
        )
        val listed = inventory.list(1, InventoryFilter()) as InventoryResult.Success
        assertNull(listed.possessions.items.single().photoUrl)
    }

    @Test
    fun theSimulatedServer_refusesLikeTheRealOne() = runTest {
        val id = owned()
        fun part(type: String, size: Int) = MultipartBody.Part.createFormData(
            "image",
            "x",
            ByteArray(size).toRequestBody(type.toMediaType())
        )

        assertEquals(
            413,
            mock.uploadPhoto(id, part("image/jpeg", PhotoRules.MAX_BYTES.toInt() + 1)).code()
        )
        assertEquals(415, mock.uploadPhoto(id, part("text/plain", 1)).code())
        assertEquals(404, mock.uploadPhoto("missing", part("image/jpeg", 1)).code())
        assertEquals(404, mock.removePhoto("missing").code())
        assertEquals(PhotoResult.Failed(PhotoError.NotFound), photos.upload("missing", jpeg))
        test.token = null
        assertEquals(
            PhotoResult.Failed(PhotoError.Request(RequestFailure.SESSION_EXPIRED)),
            photos.remove(id)
        )
    }

    @Test
    fun overHttp_thePhotoIsAMultipartPut_andTheRefusalsHaveTheirMessage() = runTest {
        http.start()
        val api = http.retrofit().create<InventoryApi>()
        val repository = CardPhotoRepositoryImpl(api, ApiCaller(http.json), InventoryChanges())
        http.enqueue(
            200,
            """{"id":"p1","card":{"id":"c1","name":"Eevee"},"finish":"holo",""" +
                """"quantity":1,"duplicates":0,""" +
                """"photoUrl":"https://cdn.test/p1.jpg"}"""
        )
        http.enqueueError(413, "PHOTO_TOO_LARGE")
        http.enqueueError(415, "UNSUPPORTED_MEDIA_TYPE")
        http.enqueue(
            200,
            """{"id":"p1","card":{"id":"c1","name":"Eevee"},"finish":"holo",""" +
                """"quantity":1,"duplicates":0,""" +
                """"photoUrl":"http://cdn.test/p1.jpg"}"""
        )

        val sent = repository.upload("p1", jpeg) as PhotoResult.Success
        val request = http.server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/collection/items/p1/photo", request.url.encodedPath)
        assertTrue(request.headers["Content-Type"]!!.startsWith("multipart/form-data"))
        assertTrue(request.body!!.utf8().contains("name=\"image\"; filename=\"photo.jpg\""))
        assertEquals("https://cdn.test/p1.jpg", sent.possession.photoUrl)
        assertEquals(PhotoResult.Failed(PhotoError.TooLarge), repository.upload("p1", jpeg))
        assertEquals(PhotoResult.Failed(PhotoError.UnsupportedType), repository.upload("p1", jpeg))
        // A photo URL that is not https is no photo, like the catalog pictures.
        assertNull((repository.remove("p1") as PhotoResult.Success).possession.photoUrl)
        http.server.takeRequest()
        http.server.takeRequest()
        val removal = http.server.takeRequest()
        assertEquals("DELETE", removal.method)
        assertEquals("/collection/items/p1/photo", removal.url.encodedPath)
    }

    @Test
    fun theFolderOfTheDebugApp_keepsOnlyTheNamesItMade() {
        val folder = Files.createTempDirectory("photos").toFile()
        val store = DirectoryMockPhotoFiles(File(folder, "mock-photos"))

        store.save("a-1.jpg", byteArrayOf(4))
        store.save("../escape.jpg", byteArrayOf(5))

        assertArrayEquals(byteArrayOf(4), store.read("a-1.jpg"))
        assertNull(store.read("../escape.jpg"))
        assertTrue(!File(folder, "escape.jpg").exists())
        store.delete("a-1.jpg")
        assertNull(store.read("a-1.jpg"))
        folder.deleteRecursively()
    }

    @Test
    fun theRulesOfAPhoto() {
        assertNull(PhotoRules.check(1, "image/webp"))
        assertEquals(PhotoError.UnsupportedType, PhotoRules.check(1, null))
        assertEquals(PhotoError.TooLarge, PhotoRules.check(PhotoRules.MAX_BYTES + 1, "image/png"))
        assertEquals(PhotoError.Unreadable, PhotoRules.check(0, "image/png"))
        assertEquals("image/webp", MockPhotos.mimeTypeOf("x.webp"))
        assertEquals("webp", MockPhotos.extensionOf("image/webp"))
    }
}

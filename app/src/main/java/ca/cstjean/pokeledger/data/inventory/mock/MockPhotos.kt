package ca.cstjean.pokeledger.data.inventory.mock

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** Where the simulated server keeps the photos of copies, by file name. */
interface MockPhotoFiles {
    fun save(name: String, bytes: ByteArray)

    fun read(name: String): ByteArray?

    fun delete(name: String)
}

/** Nothing survives the process: for tests. */
class InMemoryMockPhotoFiles : MockPhotoFiles {
    private val files = ConcurrentHashMap<String, ByteArray>()

    override fun save(name: String, bytes: ByteArray) {
        files[name] = bytes
    }

    override fun read(name: String): ByteArray? = files[name]

    override fun delete(name: String) {
        files.remove(name)
    }
}

/** A private folder of the debug app (backups are disabled for the whole app). */
class DirectoryMockPhotoFiles(private val directory: File) : MockPhotoFiles {
    override fun save(name: String, bytes: ByteArray) {
        directory.mkdirs()
        fileOf(name)?.writeBytes(bytes)
    }

    override fun read(name: String): ByteArray? = fileOf(name)?.takeIf { it.isFile }?.readBytes()

    override fun delete(name: String) {
        fileOf(name)?.delete()
    }

    // Only names the mock made itself: never a path that leaves the folder.
    private fun fileOf(name: String): File? = name.takeIf { MockPhotos.isValidName(it) }
        ?.let { File(directory, it) }
}

/**
 * The simulated photo URLs. The `.invalid` domain is reserved and never resolved: [MockPhotoInterceptor]
 * answers these URLs from [MockPhotoFiles] inside the image loader of the debug app, so the screens load a
 * photo exactly as they would load the URL of the real server. Delete with the mocks.
 */
object MockPhotos {
    const val HOST = "photos.pokeledger.invalid"
    private val NAME = Regex("[A-Za-z0-9-]{1,80}\\.(jpg|png|webp)")

    fun urlOf(name: String) = "https://$HOST/$name"

    fun isValidName(name: String) = NAME.matches(name)

    fun extensionOf(mimeType: String) = when (mimeType) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        else -> "jpg"
    }

    fun mimeTypeOf(name: String) = when (name.substringAfterLast('.')) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }
}

/** Answers the simulated photo URLs from [files]; every other request goes to the network. */
class MockPhotoInterceptor(private val files: MockPhotoFiles) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != MockPhotos.HOST) return chain.proceed(request)
        val name = request.url.pathSegments.lastOrNull().orEmpty()
        val bytes = name.takeIf { MockPhotos.isValidName(it) }?.let(files::read)
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
        return if (bytes == null) {
            builder.code(HTTP_NOT_FOUND).message("Not Found")
                .body(ByteArray(0).toResponseBody(null))
                .build()
        } else {
            builder.code(HTTP_OK).message("OK")
                .body(bytes.toResponseBody(MockPhotos.mimeTypeOf(name).toMediaType()))
                .build()
        }
    }

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_NOT_FOUND = 404
    }
}

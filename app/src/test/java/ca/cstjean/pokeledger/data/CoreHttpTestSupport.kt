package ca.cstjean.pokeledger.data

import ca.cstjean.pokeledger.di.NetworkModule
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** A local server answering the Core payloads of docs/api/inventory.md, for the HTTP tests. */
class CoreHttpTestSupport {
    val server = MockWebServer()
    val json: Json = NetworkModule.json()

    fun start() = server.start()

    fun close() = server.close()

    fun retrofit(): Retrofit = Retrofit.Builder()
        .baseUrl(server.url("/"))
        .client(OkHttpClient())
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    fun enqueue(code: Int, body: String) {
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build()
        )
    }

    fun enqueueError(code: Int, errorCode: String, vararg fields: Pair<String, String>) {
        val errors = fields.joinToString(",") { (field, fieldCode) ->
            """{"field":"$field","code":"$fieldCode"}"""
        }
        enqueue(
            code,
            """{"statusCode":$code,"code":"$errorCode","message":"x","errors":[$errors]}"""
        )
    }

    companion object {
        const val CARD =
            """{"id":"c1","name":"Eevee","setId":"sv3pt5","setName":"151","number":"133",""" +
                """"printedTotal":165,"supertype":"Pokémon","rarity":"Common",""" +
                """"nationalPokedexNumbers":[133],"imageSmall":"https://img.test/c1.png",""" +
                """"availableFinishes":["normal","holo"],"isLocal":false,"extra":true}"""
    }
}

package ca.cstjean.pokeledger.domain.catalog

import ca.cstjean.pokeledger.domain.common.RequestFailure
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A Pokémon the catalog has cards of, for the Pokémon filter of the catalogue and the inventory. It is
 * identified by its national Pokédex number, never by the collector number nor by a provider id; [name] is
 * the name the provider gives (in English, like the cards).
 */
data class PokemonSpecies(val pokedexNumber: Int, val name: String)

sealed interface PokemonResult {
    data class Success(val pokemon: List<PokemonSpecies>) : PokemonResult

    data class Failed(val failure: RequestFailure) : PokemonResult
}

/**
 * The Pokémon of the catalog, read once for the screens that filter by Pokémon (catalogue, Inventaire and
 * Doubles), like [SharedSets]: sent again while it has not succeeded, or when [get] is called with `force`.
 */
@Singleton
class SharedPokemon @Inject constructor(private val catalog: CatalogRepository) {
    private val mutex = Mutex()
    private var cached: List<PokemonSpecies>? = null

    suspend fun get(force: Boolean = false): PokemonResult = mutex.withLock {
        cached?.takeUnless { force }?.let { PokemonResult.Success(it) }
            ?: catalog.pokemon().also { if (it is PokemonResult.Success) cached = it.pokemon }
    }
}

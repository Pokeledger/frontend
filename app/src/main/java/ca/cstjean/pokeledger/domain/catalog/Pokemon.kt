package ca.cstjean.pokeledger.domain.catalog

import ca.cstjean.pokeledger.domain.common.RequestFailure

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

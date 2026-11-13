package ca.cstjean.pokeledger

import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Access to the installed debug transport for the opt-in device integration benchmark. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TimingApis {
    fun catalog(): CatalogApi
}

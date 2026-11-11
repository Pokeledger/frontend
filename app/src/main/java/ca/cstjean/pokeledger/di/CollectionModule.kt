package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.catalog.CatalogRepositoryImpl
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.inventory.CardPhotoRepositoryImpl
import ca.cstjean.pokeledger.data.inventory.InventoryRepositoryImpl
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.inventory.CardPhotoRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton
import retrofit2.Retrofit
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
object CollectionModule {
    /**
     * Mock switch of the catalog feature (`pokeledger.mock.catalog`). To remove the mock, delete
     * data/catalog/mock, the `mock` parameter and the switch, and keep the Retrofit implementation.
     */
    @Provides
    @Singleton
    fun catalogApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockCatalogApi>
    ): CatalogApi = if (BuildConfig.MOCK_CATALOG) mock.get() else retrofit.get().create()

    /**
     * Mock switch of the inventory feature (`pokeledger.mock.inventory`), same removal as the catalog.
     * Singleton: the simulated inventory lives in memory and must survive screen changes.
     */
    @Provides
    @Singleton
    fun inventoryApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockInventoryApi>
    ): InventoryApi = if (BuildConfig.MOCK_INVENTORY) mock.get() else retrofit.get().create()
}

@Module
@InstallIn(SingletonComponent::class)
interface CollectionBindings {
    @Binds
    fun catalogRepository(impl: CatalogRepositoryImpl): CatalogRepository

    @Binds
    fun inventoryRepository(impl: InventoryRepositoryImpl): InventoryRepository

    @Binds
    fun cardPhotoRepository(impl: CardPhotoRepositoryImpl): CardPhotoRepository
}

package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.catalog.CatalogRepositoryImpl
import ca.cstjean.pokeledger.data.catalog.PrintedTotalRepositoryImpl
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.inventory.CardPhotoRepositoryImpl
import ca.cstjean.pokeledger.data.inventory.InventoryRepositoryImpl
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.PrintedTotalRepository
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
        mock: Provider<MockCatalogApi>,
        server: MockServer
    ): CatalogApi = if (BuildConfig.MOCK_CATALOG) {
        mock.get()
    } else {
        val remote = retrofit.get().create<CatalogApi>()
        CoreV1CatalogApi(
            remote,
            if (BuildConfig.MOCK_SCAN) mock.get() else remote,
            server
        )
    }

    /**
     * Mock switch of the inventory feature (`pokeledger.mock.inventory`), same removal as the catalog.
     * Singleton: the simulated inventory lives in memory and must survive screen changes.
     */
    @Provides
    @Singleton
    fun inventoryApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockInventoryApi>,
        server: MockServer
    ): InventoryApi = if (BuildConfig.MOCK_INVENTORY) {
        mock.get()
    } else {
        val remote = retrofit.get().create<InventoryApi>()
        CoreV1InventoryApi(
            remote,
            if (BuildConfig.MOCK_PHOTOS) mock.get() else remote,
            server,
            if (BuildConfig.MOCK_EXPORT) mock.get() else remote
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface CollectionBindings {
    @Binds
    fun catalogRepository(impl: CatalogRepositoryImpl): CatalogRepository

    @Binds
    fun printedTotalRepository(impl: PrintedTotalRepositoryImpl): PrintedTotalRepository

    @Binds
    fun inventoryRepository(impl: InventoryRepositoryImpl): InventoryRepository

    @Binds
    fun cardPhotoRepository(impl: CardPhotoRepositoryImpl): CardPhotoRepository
}

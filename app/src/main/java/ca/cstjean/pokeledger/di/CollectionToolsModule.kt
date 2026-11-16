package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.collection.CollectionToolsRepositoryImpl
import ca.cstjean.pokeledger.data.collection.mock.MockCollectionToolsApi
import ca.cstjean.pokeledger.data.collection.remote.CollectionToolsApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.collection.CollectionToolsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton
import retrofit2.Retrofit
import retrofit2.create

/**
 * Import and statistics (N2), absent from Core main. Mock switch `pokeledger.mock.import`; with the inventory on
 * Core, the simulated import reads and writes the real stock (see MockCollectionToolsApi).
 */
@Module
@InstallIn(SingletonComponent::class)
object CollectionToolsModule {
    @Provides
    @Singleton
    fun collectionToolsApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockCollectionToolsApi>,
        inventory: Provider<InventoryApi>
    ): CollectionToolsApi {
        val real = if (BuildConfig.MOCK_INVENTORY) null else inventory.get() as? CoreV1InventoryApi
        return when {
            !BuildConfig.MOCK_IMPORT -> retrofit.get().create()

            real == null -> mock.get()

            else -> mock.get().withInventory({ real.syncForMocks() }) { cardId, finish, quantity ->
                real.addItem(AddItemRequestDto(cardId, finish, quantity)).isSuccessful
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface CollectionToolsBindings {
    @Binds
    fun collectionToolsRepository(impl: CollectionToolsRepositoryImpl): CollectionToolsRepository
}

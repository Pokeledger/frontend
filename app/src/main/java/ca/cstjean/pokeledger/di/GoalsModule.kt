package ca.cstjean.pokeledger.di

import ca.cstjean.pokeledger.BuildConfig
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.goals.GoalRepositoryImpl
import ca.cstjean.pokeledger.data.goals.mock.ConnectedMockGoalsApi
import ca.cstjean.pokeledger.data.goals.mock.MockGoalsApi
import ca.cstjean.pokeledger.data.goals.remote.GoalsApi
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.domain.goals.GoalRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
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
object GoalsModule {
    /**
     * Mock switch of the goals feature (`pokeledger.mock.goals`). To remove the mock, delete
     * data/goals/mock, the `mock` parameter and the switch, and keep the Retrofit implementation.
     * Singleton: the simulated goals live in memory and must survive screen changes.
     */
    @Provides
    @Singleton
    @Suppress("LongParameterList") // Real services, simulated state and inventory invalidation.
    fun goalsApi(
        @CoreService retrofit: Provider<Retrofit>,
        mock: Provider<MockGoalsApi>,
        catalog: CatalogApi,
        inventory: InventoryApi,
        server: MockServer,
        changes: InventoryChanges = InventoryChanges()
    ): GoalsApi = if (BuildConfig.MOCK_GOALS) {
        if (catalog is CoreV1CatalogApi && inventory is CoreV1InventoryApi) {
            ConnectedMockGoalsApi(mock.get(), catalog, inventory, server, changes)
        } else {
            mock.get()
        }
    } else {
        retrofit.get().create()
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface GoalsBindings {
    @Binds
    fun goalRepository(impl: GoalRepositoryImpl): GoalRepository
}

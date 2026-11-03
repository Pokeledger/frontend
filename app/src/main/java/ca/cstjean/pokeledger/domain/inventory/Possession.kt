package ca.cstjean.pokeledger.domain.inventory

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish

/** Cards owned by the user in one finish (RM-INV-01): the user comes from the session. */
data class Possession(val id: String, val card: CatalogCard, val finish: Finish, val quantity: Int)

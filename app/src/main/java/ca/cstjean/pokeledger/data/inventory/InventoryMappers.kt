package ca.cstjean.pokeledger.data.inventory

import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.inventory.remote.PossessionDto
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.inventory.Possession

/** A possession whose finish the app does not know cannot be shown: it is left out. */
internal fun PossessionDto.toDomain(): Possession? = Finish.fromApi(finish)?.let {
    Possession(id = id, card = card.toDomain(), finish = it, quantity = quantity)
}

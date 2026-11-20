package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.inventory.InventorySort

class CollectionControlTags(prefix: String) {
    val search = "${prefix}_search"
    val field = "${prefix}_field"
    val sort = "${prefix}_sort"

    fun sortOption(sort: InventorySort) = "${this.sort}_${sort.name}"

    fun fieldOption(field: SearchField) = "${this.field}_$field"
}

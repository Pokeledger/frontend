package ca.cstjean.pokeledger.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies

/** Test tags of the filter chips; each choice is `<chip>_<value>` (`_all` to clear). */
object FilterTags {
    const val SET = "filter_set"
    const val RARITY = "filter_rarity"
    const val FINISH = "filter_finish"
    const val CATEGORY = "filter_category"
    const val POKEMON = "filter_pokemon"
}

/** What a row of filters shows and changes. [onCategory] and [onSet] null hide the category and extension chips. */
data class CardFilterValues(
    val sets: List<CardSet>,
    val setId: String?,
    val rarity: String?,
    val finish: Finish?,
    val category: CardCategory? = null,
    /** The Pokémon offered by the Pokémon filter, and the one chosen (its Pokédex number). */
    val pokemon: List<PokemonSpecies> = emptyList(),
    val pokemonNumber: Int? = null
)

data class CardFilterActions(
    val onSet: ((String?) -> Unit)? = {},
    val onRarity: (String?) -> Unit = {},
    val onFinish: (Finish?) -> Unit = {},
    val onCategory: ((CardCategory?) -> Unit)? = null,
    /** Null hides the Pokémon chip. */
    val onPokemon: ((Int?) -> Unit)? = null
)

/**
 * The filters of the mock-up: Extension, Rareté, Finition (and Catégorie in the catalogue), then [extra]
 * controls (the quantity of the inventory). The inventory has no Extension chip in its « Par extension » tab
 * (its view is already grouped by extension). An extension that is not supported is shown, but cannot be
 * chosen (RM-CAT-09).
 */
@Composable
@Suppress("LongMethod") // A row of chips: one block per filter.
fun CardFilterRow(
    values: CardFilterValues,
    actions: CardFilterActions,
    modifier: Modifier = Modifier,
    /** One more chip after the filters (the quantity filter of the inventory). */
    extra: (@Composable RowScope.() -> Unit)? = null,
    /** The chips share the width they are given, each of the same size, instead of sliding. */
    fill: Boolean = false
) {
    val all = stringResource(R.string.filter_all)
    val unsupported = stringResource(R.string.filter_set_unsupported)
    Row(
        modifier = if (fill) {
            modifier.fillMaxWidth()
        } else {
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (fill) Arrangement.spacedBy(8.dp) else FilterSpacing
    ) {
        val chip = if (fill) Modifier.weight(1f) else Modifier
        // Chips of one size share a fixed height, so a chip with a longer text never sits higher or lower.
        val height = if (fill) FILL_CHIP_HEIGHT else null
        actions.onSet?.let { onSet ->
            FilterChipMenu(
                label = stringResource(R.string.filter_extension),
                selected = values.setId,
                options = listOf(FilterOption<String>(null, all)) + values.sets.map {
                    FilterOption(
                        it.id,
                        if (it.supported) it.name else "${it.name} ($unsupported)",
                        it.supported
                    )
                },
                onSelect = onSet,
                tag = FilterTags.SET,
                modifier = chip,
                fill = fill,
                chipHeight = height
            )
        }
        FilterChipMenu(
            label = stringResource(R.string.filter_rarity),
            selected = values.rarity,
            options = listOf(FilterOption<String>(null, all)) +
                CardQuery.KNOWN_RARITIES.map { FilterOption(it, rarityLabel(it)) },
            onSelect = actions.onRarity,
            tag = FilterTags.RARITY,
            modifier = chip,
            fill = fill,
            chipHeight = height
        )
        FilterChipMenu(
            label = stringResource(R.string.filter_finish),
            selected = values.finish,
            options = listOf(FilterOption<Finish>(null, all)) +
                Finish.entries.map { FilterOption(it, stringResource(finishLabel(it))) },
            onSelect = actions.onFinish,
            tag = FilterTags.FINISH,
            modifier = chip,
            fill = fill,
            chipHeight = height
        )
        actions.onPokemon?.let { onPokemon ->
            PokemonChip(values, onPokemon, chip, fill, height)
        }
        actions.onCategory?.let { onCategory ->
            FilterChipMenu(
                label = stringResource(R.string.filter_category),
                selected = values.category,
                options = listOf(FilterOption<CardCategory>(null, all)) +
                    CardCategory.entries.map {
                        FilterOption(it, stringResource(categoryLabel(it)))
                    },
                onSelect = onCategory,
                tag = FilterTags.CATEGORY,
                modifier = chip,
                fill = fill,
                chipHeight = height
            )
        }
        extra?.invoke(this)
    }
}

/**
 * The Pokémon filter (P2A26E1-147): one choice per Pokémon of the catalog, by Pokédex number, combined with
 * the other filters. The chip shows the chosen name.
 */
@Composable
private fun PokemonChip(
    values: CardFilterValues,
    onPokemon: (Int?) -> Unit,
    modifier: Modifier,
    fill: Boolean,
    height: Dp?
) {
    val all = stringResource(R.string.filter_all)
    FilterChipMenu(
        label = stringResource(R.string.filter_pokemon),
        selected = values.pokemonNumber,
        options = listOf(FilterOption<Int>(null, all)) + values.pokemon.map {
            FilterOption(
                it.pokedexNumber,
                stringResource(R.string.filter_pokemon_option, it.pokedexNumber, it.name),
                shortLabel = it.name
            )
        },
        onSelect = onPokemon,
        tag = FilterTags.POKEMON,
        modifier = modifier,
        fill = fill,
        chipHeight = height
    )
}

/** The height of the chips of a row that fills its width (as the view chips of the inventory). */
private val FILL_CHIP_HEIGHT = 36.dp

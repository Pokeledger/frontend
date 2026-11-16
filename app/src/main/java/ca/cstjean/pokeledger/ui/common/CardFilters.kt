package ca.cstjean.pokeledger.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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

/** Values shown by the filter row. Null actions hide the corresponding chips. */
data class CardFilterValues(
    val sets: List<CardSet>,
    val setId: String?,
    val rarity: String?,
    val finish: Finish?,
    val category: CardCategory? = null,
    /** The Pokémon offered by the Pokémon filter, and the one chosen (its Pokédex number). */
    val pokemon: List<PokemonSpecies> = emptyList(),
    val pokemonNumber: Int? = null,
    val setsReady: Boolean = true,
    /** Offers « Secrètes » (every secret card) among the rarities: the catalogue only (O1). */
    val secretOption: Boolean = false
)

data class CardFilterActions(
    val onSet: ((String?) -> Unit)? = {},
    val onRarity: (String?) -> Unit = {},
    val onFinish: (Finish?) -> Unit = {},
    val onCategory: ((CardCategory?) -> Unit)? = null,
    /** Null hides the Pokémon chip. */
    val onPokemon: ((Int?) -> Unit)? = null,
    val onOpenSetSearch: (() -> Unit)? = null,
    val onRequestSets: () -> Unit = {}
)

/**
 * The filters of the mock-up: Extension, Rareté, Finition (and Catégorie in the catalogue), then [extra]
 * controls (the quantity of the inventory). The inventory has no Extension chip in its « Par extension » tab
 * (its view is already grouped by extension). An extension that is not supported is shown, but cannot be
 * chosen (RM-CAT-09).
 */
@Composable
// One block per filter and its input.
@Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")
fun CardFilterRow(
    values: CardFilterValues,
    actions: CardFilterActions,
    modifier: Modifier = Modifier,
    /** One more chip after the filters (the quantity filter of the inventory). */
    extra: (@Composable RowScope.() -> Unit)? = null,
    /** The chips share the width they are given, each of the same size, instead of sliding. */
    fill: Boolean = false,
    searchableSets: Boolean = false
) {
    val all = stringResource(R.string.filter_all)
    val unsupported = stringResource(R.string.filter_set_unsupported)
    var panel by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = panel != null) { panel = null }
    Column {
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
                if (searchableSets) {
                    InputFilterChip(
                        label = stringResource(R.string.filter_extension),
                        value = values.sets.firstOrNull { it.id == values.setId }?.name,
                        tag = FilterTags.SET,
                        modifier = chip,
                        height = height,
                        onClick = { actions.onOpenSetSearch?.invoke() }
                    )
                } else {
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
                        chipHeight = height,
                        onOpen = actions.onRequestSets
                    )
                }
            }
            FilterChipMenu(
                label = stringResource(R.string.filter_rarity),
                selected = values.rarity,
                options = listOf(FilterOption<String>(null, all)) +
                    CardQuery.KNOWN_RARITIES.map { FilterOption(it, rarityLabel(it)) } +
                    listOfNotNull(
                        FilterOption(CardQuery.SECRET, rarityLabel(CardQuery.SECRET))
                            .takeIf { values.secretOption }
                    ),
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
                InputFilterChip(
                    label = stringResource(R.string.filter_pokemon),
                    value = values.pokemonNumber?.let { "#$it" },
                    tag = FilterTags.POKEMON,
                    modifier = chip,
                    height = height,
                    onClick = {
                        panel =
                            if (panel == FilterTags.POKEMON) null else FilterTags.POKEMON
                    }
                )
            }
            actions.onCategory?.let { onCategory ->
                FilterChipMenu(
                    label = stringResource(R.string.filter_category),
                    selected = values.category,
                    options = listOf(FilterOption<CardCategory>(null, all)) +
                        CardCategory.entries.filter { it != CardCategory.UNKNOWN }.map {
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
        when (panel) {
            FilterTags.POKEMON -> PokemonNumberForm(values.pokemonNumber) {
                panel = null
                actions.onPokemon?.invoke(it)
            }
        }
    }
}

/** The height of the chips of a row that fills its width. */
private val FILL_CHIP_HEIGHT = 36.dp

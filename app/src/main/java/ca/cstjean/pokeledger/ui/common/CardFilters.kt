package ca.cstjean.pokeledger.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.Finish

/** Test tags of the filter chips; each choice is `<chip>_<value>` (`_all` to clear). */
object FilterTags {
    const val SET = "filter_set"
    const val RARITY = "filter_rarity"
    const val FINISH = "filter_finish"
    const val CATEGORY = "filter_category"
}

/** What a row of filters shows and changes. [onCategory] and [onSet] null hide the category and extension chips. */
data class CardFilterValues(
    val sets: List<CardSet>,
    val setId: String?,
    val rarity: String?,
    val finish: Finish?,
    val category: CardCategory? = null
)

data class CardFilterActions(
    val onSet: ((String?) -> Unit)? = {},
    val onRarity: (String?) -> Unit = {},
    val onFinish: (Finish?) -> Unit = {},
    val onCategory: ((CardCategory?) -> Unit)? = null
)

/**
 * The filters of the mock-up: Extension, Rareté, Finition (and Catégorie in the catalogue). The inventory has no
 * Extension chip (its view is already grouped by extension). An extension that is not supported is shown, but
 * cannot be chosen (RM-CAT-09).
 */
@Composable
fun CardFilterRow(
    values: CardFilterValues,
    actions: CardFilterActions,
    modifier: Modifier = Modifier,
    /** One more chip after the filters (the inventory's order by quantity). */
    extra: (@Composable () -> Unit)? = null
) {
    val all = stringResource(R.string.filter_all)
    val unsupported = stringResource(R.string.filter_set_unsupported)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = FilterSpacing
    ) {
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
                tag = FilterTags.SET
            )
        }
        FilterChipMenu(
            label = stringResource(R.string.filter_rarity),
            selected = values.rarity,
            options = listOf(FilterOption<String>(null, all)) +
                CardQuery.KNOWN_RARITIES.map { FilterOption(it, rarityLabel(it)) },
            onSelect = actions.onRarity,
            tag = FilterTags.RARITY
        )
        FilterChipMenu(
            label = stringResource(R.string.filter_finish),
            selected = values.finish,
            options = listOf(FilterOption<Finish>(null, all)) +
                Finish.entries.map { FilterOption(it, stringResource(finishLabel(it))) },
            onSelect = actions.onFinish,
            tag = FilterTags.FINISH
        )
        actions.onCategory?.let { onCategory ->
            FilterChipMenu(
                label = stringResource(R.string.filter_category),
                selected = values.category,
                options = listOf(FilterOption<CardCategory>(null, all)) +
                    CardCategory.entries.map {
                        FilterOption(it, stringResource(categoryLabel(it)))
                    },
                onSelect = onCategory,
                tag = FilterTags.CATEGORY
            )
        }
        extra?.invoke()
    }
}

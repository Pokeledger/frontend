package ca.cstjean.pokeledger.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import kotlinx.coroutines.launch

/**
 * « Remonter en haut »: a small round button in the bottom-right corner of a long list, shown once the search
 * and the filters at the top of the list are scrolled out of view (P2A26E1-152). [onScrollToTop] scrolls the
 * list back to its first item, where the filters are.
 */
@Composable
fun BoxScope.ScrollToTopButton(
    visible: Boolean,
    onScrollToTop: suspend () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut(),
        modifier = modifier.align(Alignment.BottomEnd).padding(16.dp)
    ) {
        SmallFloatingActionButton(
            onClick = { scope.launch { onScrollToTop() } },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.testTag(tag)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_up),
                contentDescription = stringResource(R.string.scroll_to_top)
            )
        }
    }
}

package ca.cstjean.pokeledger.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.auth.SessionUser
import ca.cstjean.pokeledger.domain.auth.UserRole
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme

/**
 * First private screen, with access to the catalogue, inventory and sign-out.
 */
@Composable
@Suppress("LongMethod", "LongParameterList") // One button and one callback per destination.
fun HomeScreen(
    user: SessionUser,
    onSignOut: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenCatalogue: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenGoals: () -> Unit = {}
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = stringResource(R.string.home_greeting, user.username),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(HomeTags.GREETING).semantics { heading() }
            )
            if (user.role == UserRole.ADMIN) {
                Text(
                    text = stringResource(R.string.home_admin),
                    modifier = Modifier.testTag(HomeTags.ADMIN)
                )
            }
            Text(
                text = stringResource(R.string.home_placeholder),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onOpenInventory,
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .testTag(HomeTags.INVENTORY)
            ) {
                Text(stringResource(R.string.home_open_inventory))
            }
            Button(
                onClick = onOpenCatalogue,
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .testTag(HomeTags.CATALOGUE)
            ) {
                Text(stringResource(R.string.home_open_catalogue))
            }
            Button(
                onClick = onOpenGoals,
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .testTag(HomeTags.GOALS)
            ) {
                Text(stringResource(R.string.home_open_goals))
            }
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .testTag(HomeTags.SIGN_OUT)
            ) {
                Text(stringResource(R.string.home_sign_out))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    PokeLedgerTheme {
        HomeScreen(
            user = SessionUser("1", "Ash_Ketchum", UserRole.ADMIN),
            onSignOut = {},
            onOpenInventory = {},
            onOpenCatalogue = {}
        )
    }
}

package ca.cstjean.pokeledger.ui.login

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.cstjean.pokeledger.R

/*
 * The shared frame of the three account screens (sign-in, sign-up, password recovery): the logo and the name of
 * the app, one card with the title and the form, and the way to the other screen under the card. One field style,
 * one main button per card; the other actions are links, so the main one is never lost among buttons of the same
 * size.
 */

private val CardShape = RoundedCornerShape(24.dp)
private val FieldShape = RoundedCornerShape(14.dp)
private val NoticeShape = RoundedCornerShape(14.dp)
private val MaxCardWidth = 480.dp
private val LogoSize = 88.dp

/** The texts of the top of an account card: its [title] and, under it, a short [subtitle]. */
data class AuthHeading(
    val title: String,
    val subtitle: String? = null,
    val overline: String? = null
)

@Composable
fun AuthScaffold(
    heading: AuthHeading,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
    form: @Composable ColumnScope.() -> Unit
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
        ) {
            Brand()
            Surface(
                modifier = Modifier.widthIn(max = MaxCardWidth).fillMaxWidth(),
                shape = CardShape,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CardHeading(heading)
                    form()
                }
            }
            footer?.invoke()
        }
    }
}

@Composable
private fun Brand() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_logo),
            contentDescription = null,
            modifier = Modifier.size(LogoSize).clip(CircleShape)
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = stringResource(R.string.app_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CardHeading(heading: AuthHeading) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        heading.overline?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Text(
            text = heading.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )
        heading.subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/** How a field of an account form reads and behaves; [secret] fields hide their text unless [revealed]. */
data class AuthFieldSpec(
    val label: String,
    val tag: String,
    val contentType: ContentType,
    val keyboard: KeyboardOptions,
    val secret: Boolean = false,
    val revealed: Boolean = false,
    val onDone: () -> Unit = {},
    val trailing: (@Composable () -> Unit)? = null
)

/** One field of an account form; [error] replaces the [hint] under it. */
@Composable
@Suppress("LongParameterList") // A Compose control: each parameter is one independent input.
fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    spec: AuthFieldSpec,
    enabled: Boolean,
    error: String? = null,
    hint: String? = null
) {
    val supporting = error ?: hint
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(spec.label) },
        supportingText = supporting?.let { text -> { Text(text) } },
        isError = error != null,
        enabled = enabled,
        singleLine = true,
        visualTransformation =
            if (spec.secret &&
                !spec.revealed
            ) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
        trailingIcon = spec.trailing,
        keyboardOptions = spec.keyboard,
        keyboardActions = KeyboardActions(onDone = { spec.onDone() }),
        shape = FieldShape,
        // Focus marks use the readable accent (secondary), not the button accent.
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.secondary,
            focusedLabelColor = MaterialTheme.colorScheme.secondary,
            cursorColor = MaterialTheme.colorScheme.secondary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            disabledContainerColor = MaterialTheme.colorScheme.surface,
            errorContainerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(spec.tag)
            .semantics {
                contentType = spec.contentType
                if (error != null) error(error)
            }
    )
}

/** « Afficher » / « Masquer » at the end of a password field. */
@Composable
fun RevealToggle(revealed: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    AuthLink(
        text = stringResource(
            if (revealed) R.string.login_hide_password else R.string.login_show_password
        ),
        onClick = onToggle,
        enabled = enabled
    )
}

/** A message in the card: an error, or information about why the user is here. */
@Composable
fun AuthNotice(text: String, tag: String, isError: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = if (isError) scheme.errorContainer else scheme.secondaryContainer,
        contentColor = if (isError) scheme.onErrorContainer else scheme.onSecondaryContainer,
        shape = NoticeShape,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

/** A secondary action written as a link, in the readable accent. */
@Composable
fun AuthLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.secondary
        ),
        modifier = modifier
    ) {
        Text(text, fontWeight = FontWeight.Bold)
    }
}

/** Under the card: « Pas encore de compte ? Créer un compte ». */
@Composable
fun AuthFooter(
    question: String,
    action: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = question,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        AuthLink(
            text = action,
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.testTag(tag)
        )
    }
}

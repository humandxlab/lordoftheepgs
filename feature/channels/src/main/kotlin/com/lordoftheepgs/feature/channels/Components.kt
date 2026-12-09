@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.channels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassDialog
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType

/** Requests focus once the target is attached; lazy items appear a frame or two after composition. */
internal suspend fun FocusRequester.requestWhenReady() {
    repeat(12) {
        if (runCatching { requestFocus() }.isSuccess) return
        withFrameNanos { }
    }
}

/** Row surface used for lists and steppers: 60dp, no outline at rest, lift + light border + glow on focus. */
@Composable
internal fun FocusRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 60.dp).let { m -> if (description != null) m.semantics { contentDescription = description } else m },
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) LotSurface.Ink.copy(alpha = 0.12f) else LotSurface.Ink.copy(alpha = 0.05f),
            contentColor = LotSurface.TextPrimary,
            focusedContainerColor = LotSurface.Raised,
            focusedContentColor = LotSurface.OnFocused,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(LotFocus.Glow, LotFocus.GlowElevation)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
        content = { content() },
    )
}

/** A focusable list row: title, optional subtitle, and an optional marker such as "Hidden" on the right. */
@Composable
internal fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    marker: String? = null,
    selected: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val colors = LocalGuideColors.current
    FocusRow(
        onClick = onClick,
        modifier = modifier.let { if (focusRequester != null) it.focusRequester(focusRequester) else it },
        selected = selected,
        description = listOfNotNull(title, subtitle, marker).joinToString(". "),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = LotSpace.l, vertical = LotSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LotSpace.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = if (selected) LotType.BodyStrong else LotType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = LotType.Label, color = LotSurface.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (marker != null) Text(marker, style = LotType.Label, color = colors.stale)
        }
    }
}

/** Frosted modal. Back dismisses; the caller's buttons go in [content]. */
@Composable
internal fun DialogCard(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        GlassDialog(title = title, width = 600.dp, content = content)
    }
}

internal class MenuItem(val label: String, val onClick: () -> Unit)

/** A dialog of choices; the first one takes focus. Every choice closes it. */
@Composable
internal fun MenuDialog(title: String, choices: List<MenuItem>, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestWhenReady() }
    DialogCard(title, onDismiss) {
        LazyColumn(
            Modifier.heightIn(max = 340.dp).focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
            contentPadding = PaddingValues(LotSpace.xs),
        ) {
            items(choices.size) { i ->
                ListRow(choices[i].label, focusRequester = if (i == 0) focus else null) {
                    onDismiss()
                    choices[i].onClick()
                }
            }
        }
        LotButton("Cancel", onDismiss)
    }
}

/** Asks for one line of text. */
@Composable
internal fun TextPromptDialog(title: String, label: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val submit = { onDismiss(); onConfirm(text.trim()) }
    DialogCard(title, onDismiss) {
        LabelledField(label, text, { text = it }, autoFocus = true, imeAction = ImeAction.Done, onImeAction = { submit() })
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
            LotButton(confirm, { submit() }, primary = true)
            LotButton("Cancel", onDismiss)
        }
    }
}

/**
 * A labelled single-line text field with a focus border, for D-pad use. [imeAction] Next moves focus down,
 * Search and Done run [onImeAction] (or just move on when it is null).
 */
@Composable
internal fun LabelledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    masked: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    hint: String = "",
    autoFocus: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
) {
    val colors = LocalGuideColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    if (autoFocus) LaunchedEffect(Unit) { focus.requestWhenReady() }
    val advance = { if (onImeAction != null) onImeAction() else focusManager.moveFocus(FocusDirection.Down) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
        Text(label, style = LotType.Label, color = LotSurface.TextSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            interactionSource = source,
            visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = if (masked) KeyboardType.Password else keyboardType,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(onNext = { advance() }, onDone = { advance() }, onSearch = { advance() }),
            textStyle = LotType.Body.copy(color = LotSurface.TextPrimary),
            cursorBrush = SolidColor(colors.nowLine),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .background(if (focused) LotSurface.Raised else LotSurface.Ink.copy(alpha = 0.06f), LotShape.Card)
                .let { if (focused) it.border(LotFocus.BorderWidth, LotFocus.Border, LotShape.Card) else it }
                .padding(horizontal = LotSpace.l, vertical = LotSpace.m),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && hint.isNotEmpty()) Text(hint, style = LotType.Body, color = LotSurface.TextTertiary)
                    inner()
                }
            },
        )
    }
}

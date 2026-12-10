package com.lordoftheepgs.feature.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType

/** A labelled single-line text field. Focus shows the light violet border; D-pad Down/Up moves between fields. */
/** The form's main button (Add playlist): Down from a form's last field, or from any field with nothing below, goes here. */
internal val LocalFormPrimary = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.ui.focus.FocusRequester?> { null }

@Composable
internal fun LabelledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    masked: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    hint: String = "",
    /** Done on the last field of a form; everything else uses Next. */
    last: Boolean = false,
    onDone: () -> Unit = {},
) {
    val colors = LocalGuideColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    val formPrimary = LocalFormPrimary.current
    val shape = LotShape.Card
    // Password fields get a Show/Hide button to the right, so a typo made with the remote can be checked.
    var revealed by remember { mutableStateOf(false) }
    val hidden = masked && !revealed
    // TV norm: moving onto a field with the D-pad doesn't open the on-screen keyboard; OK does. Otherwise the
    // keyboard swallows the arrows and the remote can't move past the field.
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var wantKeyboard by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(focused) {
        if (!focused) { wantKeyboard = false; return@LaunchedEffect }
        repeat(3) {
            kotlinx.coroutines.delay(80)
            if (!wantKeyboard) keyboard?.hide()
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
        Text(label, style = LotType.Label, color = LotSurface.TextSecondary)
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            interactionSource = source,
            visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (masked) KeyboardType.Password else keyboardType,
                imeAction = if (last) ImeAction.Done else ImeAction.Next,
                autoCorrectEnabled = false,
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Next) },
                onDone = { onDone() },
            ),
            textStyle = LotType.Headline.copy(color = LotSurface.TextPrimary, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal),
            cursorBrush = SolidColor(colors.nowLine),
            modifier = Modifier
                // Single-line fields: D-pad Up and Down always move to the next control, keyboard open
                // or closed, so a remote never gets stuck in a box.
                .onPreviewKeyEvent { e ->
                    val ok = e.key == androidx.compose.ui.input.key.Key.DirectionCenter ||
                        e.key == androidx.compose.ui.input.key.Key.Enter ||
                        e.key == androidx.compose.ui.input.key.Key.NumPadEnter
                    if (ok && !wantKeyboard) {
                        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) { wantKeyboard = true; keyboard?.show() }
                        return@onPreviewKeyEvent true
                    }
                    if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    // Not typing: Left and Right move between fields like any other control, not the caret.
                    if (!wantKeyboard) when (e.key) {
                        androidx.compose.ui.input.key.Key.DirectionLeft -> return@onPreviewKeyEvent focusManager.moveFocus(FocusDirection.Left)
                        androidx.compose.ui.input.key.Key.DirectionRight -> return@onPreviewKeyEvent focusManager.moveFocus(FocusDirection.Right)
                        else -> {}
                    }
                    when (e.key) {
                        androidx.compose.ui.input.key.Key.DirectionDown -> {
                            // A column's last field can sit above empty space (EPG URL, MAC address): go to the
                            // form's main button rather than nowhere.
                            val primary = formPrimary
                            if (last && primary != null) runCatching { primary.requestFocus() }.isSuccess
                            else focusManager.moveFocus(FocusDirection.Down) || (primary != null && runCatching { primary.requestFocus() }.isSuccess)
                        }
                        androidx.compose.ui.input.key.Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                        else -> false
                    }
                }
                .weight(1f)
                .heightIn(min = 52.dp)
                .background(if (focused) LotSurface.Raised else LotSurface.Ink.copy(alpha = 0.06f), shape)
                .border(
                    if (focused) LotFocus.BorderWidth else 0.dp,
                    if (focused) LotFocus.Border else Color.Transparent,
                    shape,
                )
                .padding(horizontal = LotSpace.l, vertical = LotSpace.m),
            decorationBox = { inner ->
                if (value.isEmpty() && hint.isNotEmpty()) {
                    Text(hint, style = LotType.Headline, color = LotSurface.TextTertiary)
                }
                inner()
            },
        )
        if (masked) {
            com.lordoftheepgs.core.designsystem.LotButton(if (revealed) "Hide" else "Show", onClick = { revealed = !revealed })
        }
        }
    }
}

/** A full-width list row (file browser). Focus lifts it with the violet border; no outline at rest. */
@Composable
internal fun BrowserRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    emphasised: Boolean = false,
) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(LotShape.Card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LotSurface.Ink.copy(alpha = 0.06f),
            contentColor = if (emphasised) LotFocus.Border else LotSurface.TextPrimary,
            focusedContainerColor = colors.focusedCell,
            focusedContentColor = LotSurface.OnFocused,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(LotFocus.BorderWidth, LotFocus.Border), shape = LotShape.Card),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = LotFocus.CellScale),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = LotSpace.l, vertical = LotSpace.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f), style = LotType.Body, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (trailing != null) Text(trailing, style = LotType.Body, color = LotSurface.TextSecondary)
        }
    }
}

package io.github.danix29.irontier.presentation.components

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.presentation.theme.IronColors

val ButtonShape = RoundedCornerShape(16.dp)
val PanelShape = RoundedCornerShape(20.dp)
val ScreenPadding = 20.dp
private val ActionHeight = 60.dp
private const val METER_MILLIS = 500

/** The main action of a screen. There is at most one, always near the thumb. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.sink(source).fillMaxWidth().heightIn(min = ActionHeight),
        enabled = enabled,
        interactionSource = source,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = IronColors.RaisedHigh,
            disabledContentColor = IronColors.ChalkMuted,
        ),
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = IronColors.Chalk,
) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.sink(source).heightIn(min = 48.dp),
        interactionSource = source,
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.dp, IronColors.Edge),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = IronColors.Raised, contentColor = color),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    IconButton(onClick, modifier.size(48.dp), enabled) { Icon(icon, contentDescription = label) }
}

/** One choice out of two or three, as a single switch whose mark slides to the chosen one. */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val place = animateFloatAsState(options.indexOf(selected).toFloat(), spring(dampingRatio = 0.78f, stiffness = 500f), label = "mark")
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(IronColors.Black, ButtonShape)
            .border(1.dp, IronColors.Edge, ButtonShape)
            .padding(4.dp)
            .drawBehind {
                val mark = Size(size.width / options.size, size.height)
                drawRoundRect(IronColors.Chalk, Offset(mark.width * place.value, 0f), mark, CornerRadius(12.dp.toPx()))
            }
            .selectableGroup(),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val color by animateColorAsState(if (isSelected) IronColors.Black else IronColors.ChalkMuted, label = "text")
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 16.sp, stepSize = 0.5.sp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .sink(source)
            .heightIn(min = 48.dp)
            .clip(ButtonShape)
            .background(if (selected) IronColors.Chalk else IronColors.Raised)
            .border(1.dp, if (selected) IronColors.Chalk else IronColors.Edge, ButtonShape)
            .selectable(selected, source, LocalIndication.current, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) IronColors.Black else IronColors.Chalk,
        )
    }
}

/** Several choices that wrap onto as many lines as they need. */
@Composable
fun <T> Choices(
    options: List<T>,
    isSelected: (T) -> Boolean,
    label: @Composable (T) -> String,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { Choice(label(it), isSelected(it), { onClick(it) }) }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier
            .then(if (onClick != null) Modifier.sink(source) else Modifier)
            .fillMaxWidth()
            .clip(PanelShape)
            .background(IronColors.Raised)
            .border(1.dp, IronColors.Edge, PanelShape)
            .then(if (onClick != null) Modifier.clickable(source, LocalIndication.current, onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

/** A value between two large buttons, that go on while they are held. Tapping the value opens [onEdit] to type it. */
@Composable
fun Stepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null,
    large: Boolean = false,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = IronColors.ChalkMuted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(IronIcons.Remove, stringResource(R.string.decrease, label), onMinus)
            Box(
                Modifier
                    .weight(1f)
                    .clip(ButtonShape)
                    .then(if (onEdit != null) Modifier.clickable(onClick = onEdit) else Modifier)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                RollingNumber(value, if (large) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall)
            }
            RoundButton(IronIcons.Add, stringResource(R.string.increase, label), onPlus)
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val step = rememberRepeating(source) {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        onClick()
    }
    Box(
        Modifier
            .sink(source)
            .size(48.dp)
            .clip(CircleShape)
            .background(IronColors.RaisedHigh)
            .border(1.dp, IronColors.Edge, CircleShape)
            .clickable(source, LocalIndication.current, role = Role.Button, onClick = step),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label)
    }
}

/** Share of a whole. It fills up when it appears and goes from one value to the next. */
@Composable
fun Meter(fraction: Float, modifier: Modifier = Modifier, color: Color = IronColors.Chalk) {
    val filled = remember { Animatable(0f) }
    LaunchedEffect(fraction) { filled.animateTo(fraction.coerceIn(0f, 1f), tween(METER_MILLIS, easing = EaseOutCubic)) }
    Spacer(
        modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(IronColors.Edge).drawBehind {
            drawRoundRect(color, size = Size(size.width * filled.value, size.height), cornerRadius = CornerRadius(size.height / 2))
        },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isDestructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, IronColors.Edge, PanelShape),
        shape = PanelShape,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
            ) {
                Text(confirm, color = if (isDestructive) IronColors.Error else IronColors.Chalk)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = IronColors.ChalkMuted) } },
    )
}

@Composable
fun NumberDialog(
    title: String,
    initial: String,
    isValid: (Double) -> Boolean,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    val value = field.text.toDecimalOrNull()?.takeIf(isValid)
    val confirm = {
        if (value != null) {
            onConfirm(value)
            onDismiss()
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, IronColors.Edge, PanelShape),
        shape = PanelShape,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                modifier = Modifier.focusRequester(focus),
                singleLine = true,
                isError = value == null,
                textStyle = MaterialTheme.typography.headlineMedium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { confirm() },
            )
        },
        confirmButton = { TextButton(confirm, enabled = value != null) { Text(stringResource(R.string.accept)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = IronColors.ChalkMuted) } },
    )
}

/** Asks for a short text. */
@Composable
fun TextDialog(title: String, initial: String, maxLength: Int, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    val confirm = {
        if (field.text.isNotBlank()) {
            onConfirm(field.text.trim())
            onDismiss()
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, IronColors.Edge, PanelShape),
        shape = PanelShape,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { if (it.text.length <= maxLength) field = it },
                modifier = Modifier.focusRequester(focus),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { confirm() },
            )
        },
        confirmButton = { TextButton(confirm, enabled = field.text.isNotBlank()) { Text(stringResource(R.string.accept)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = IronColors.ChalkMuted) } },
    )
}

/** A setting with its explanation. The whole row is the target. */
@Composable
fun ToggleRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = IronColors.ChalkMuted)
            }
        }
        Switch(
            checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                uncheckedTrackColor = IronColors.RaisedHigh,
                uncheckedBorderColor = IronColors.ChalkMuted,
                uncheckedThumbColor = IronColors.ChalkMuted,
            ),
        )
    }
}

/** Digits only; whoever uses it decides whether the number makes sense. */
@Composable
fun NumberField(
    value: String,
    @StringRes label: Int,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxLength: Int = 5,
    isError: Boolean = false,
    isDecimal: Boolean = false,
) {
    OutlinedTextField(
        value,
        { text -> if (text.length <= maxLength && text.all { it.isDigit() || (isDecimal && it in ".,") }) onChange(text) },
        modifier,
        label = { Text(stringResource(label), maxLines = 1) },
        isError = isError,
        singleLine = true,
        shape = ButtonShape,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isDecimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Next,
        ),
    )
}

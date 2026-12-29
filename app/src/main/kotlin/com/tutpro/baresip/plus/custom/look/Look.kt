// baresip+ M3: the look of the big form screens that stay upstream's (settings, account, audio,
// contact editor, about). Those files import Text, Switch and TopAppBar (and clickable, for the
// help of text fields) from here instead of from material3: one import line each, and not a line of their code. The signatures are
// material3's; what upstream hard-codes (18 sp labels, bold titles, coloured bars) is mapped to
// the theme's type scale and colours.
package com.tutpro.baresip.plus.custom.look

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tutpro.baresip.plus.R
import androidx.compose.foundation.clickable as foundationClickable
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TopAppBar as M3TopAppBar

/** The text composed last. Upstream's rows are a label followed by a switch, in that order and
 *  without a link between them; [Switch] takes its name for screen readers from here, once, so
 *  that it never gets the name of another row. */
private var lastLabel = ""

/** Upstream's size of a form label. In bold it is a row that opens another screen. */
private val LABEL = 18.sp

/** True for the title of a [TopAppBar], which stays on one line. */
private val LocalInTitle = staticCompositionLocalOf { false }

/** Plain Material 3 bar. [colors] is what upstream passes (a tinted bar) and is not used. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    @Suppress("UNUSED_PARAMETER") colors: TopAppBarColors? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null
) = M3TopAppBar(
    title = { CompositionLocalProvider(LocalInTitle provides true, content = title) },
    modifier = modifier,
    navigationIcon = navigationIcon,
    actions = actions,
    windowInsets = windowInsets,
    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    scrollBehavior = scrollBehavior
)

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors = SwitchDefaults.colors(),
    interactionSource: MutableInteractionSource? = null
) {
    val label = remember { lastLabel.removePrefix("\u2022").trim().also { lastLabel = "" } }
    M3Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.semantics { if (label.isNotEmpty()) contentDescription = label },
        thumbContent = thumbContent,
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource
    )
}

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current
) {
    // The ringtone's name can be long. It follows its label in the row and gets half of it, as
    // otherwise it would leave the label no room.
    val ringtone = stringResource(R.string.ringtone)
    val isRingtoneName = remember { fontSize == LABEL && text != ringtone && lastLabel == ringtone }
    if (fontSize == LABEL && fontWeight == FontWeight.Bold) {
        if (text == ringtone) lastLabel = text
        Row(modifier = modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            M3Text(text, modifier = Modifier.weight(1f), color = color, style = MaterialTheme.typography.bodyLarge)
            if (text != ringtone)  // its value follows
                M3Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val label = fontSize == LABEL
    lastLabel = text
    // Sizes without a weight of their own come from the type scale; other bold texts are
    // titles and field labels, which already have the right style from their component.
    val themed = when (fontSize) {
        LABEL -> MaterialTheme.typography.bodyLarge
        24.sp -> MaterialTheme.typography.headlineSmall
        else -> style
    }
    val own = themed === style
    M3Text(
        text = text,
        modifier = (if (isRingtoneName) modifier.fillMaxWidth(0.5f) else modifier)
            .then(if (label) Modifier.heightIn(min = 48.dp).wrapContentHeight() else Modifier),
        color = color,
        fontSize = if (own) fontSize else TextUnit.Unspecified,
        fontStyle = fontStyle,
        fontWeight = if (fontWeight == FontWeight.Bold && fontSize == TextUnit.Unspecified) null else fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = if (isRingtoneName) TextAlign.End else textAlign,
        lineHeight = lineHeight,
        overflow = if (LocalInTitle.current) TextOverflow.Ellipsis else overflow,
        softWrap = softWrap,
        maxLines = if (LocalInTitle.current) 1 else maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = themed
    )
}

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    // Relative, as formatted text (About) mixes headings and body text.
    style: TextStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = 1.4.em)
) = M3Text(text = text, modifier = modifier, color = color, style = style)

/** Help for text fields. Upstream opens it with a tap on the field, but the field takes the tap for
 *  its cursor. So a field (the only thing upstream gives exactly this modifier) gets a help
 *  button beside it, and everything else stays as it is.
 *
 *  A file imports this next to foundation's clickable, without changing that import: Kotlin
 *  prefers the function that needs no default arguments, which is this one. */
fun Modifier.clickable(onClick: () -> Unit): Modifier =
    if (this == Modifier.fillMaxWidth()) then(Modifier.helpButton(onClick)) else foundationClickable(onClick = onClick)

private val HELP_WIDTH = 48.dp
private val HELP_ICON = 24.dp

private fun Modifier.helpButton(onClick: () -> Unit) = composed {
    val icon = rememberVectorPainter(Icons.AutoMirrored.Outlined.HelpOutline)
    val tint = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant)
    val help = stringResource(R.string.m3_help)
    val open by rememberUpdatedState(onClick)
    this
        .semantics { customActions = listOf(CustomAccessibilityAction(help) { open(); true }) }
        // Only taps beside the field come here: it takes those on itself.
        .pointerInput(Unit) { detectTapGestures { open() } }
        .drawBehind {
            val side = HELP_ICON.toPx()
            val gap = (HELP_WIDTH.toPx() - side) / 2
            translate(
                left = if (layoutDirection == LayoutDirection.Rtl) gap else size.width - gap - side,
                // The field leaves 8 dp above it for its label.
                top = (size.height + 8.dp.toPx() - side) / 2
            ) { with(icon) { draw(Size(side, side), colorFilter = tint) } }
        }
        .padding(end = HELP_WIDTH)
}

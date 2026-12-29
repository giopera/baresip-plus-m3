package com.tutpro.baresip.plus.custom

// baresip+ M3: building blocks shared by the phone-style screens (PhoneHome, PhoneDialer,
// PhoneCall). Everything here is fork code; upstream only calls PhoneHome (MainScreen.kt).

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.CustomElements
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.Utils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

/** Switch for the phone-style main screen; false shows upstream's layout again. */
const val PHONE_UI = true

/** Answer/call green and hang-up red. Fixed hues, like every phone app, so they read the same with
 *  dynamic colour. Both keep a contrast of 3:1 or more with their white icon and with the light
 *  and dark backgrounds. */
internal val CallGreen = Color(0xFF1E8E3E)
internal val HangupRed = Color(0xFFD32F2F)

/** From this window width on (M3's medium class: tablets, and phones in landscape) navigation
 *  moves to a rail at the side. */
internal val RAIL_MIN_WIDTH = 600.dp

/** Widest a list or form gets on large windows. */
internal val CONTENT_MAX_WIDTH = 840.dp

/** Too low to stack a keypad under other content, as on a phone in landscape: use two panes. */
internal fun isShort(width: Dp, height: Dp) = height < 520.dp && width > height

/** A short label under an icon. Large system text shrinks to fit instead of breaking in the
 *  middle of a word. */
@Composable
internal fun FittingLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified
) {
    Text(
        text,
        modifier = modifier,
        style = style,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = if (text.trim().any { it.isWhitespace() }) 2 else 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp)
    )
}

internal fun peerName(ctx: Context, peerUri: String, account: Account): String =
    Contact.findContact(peerUri)?.name() ?: Utils.friendlyUri(ctx, peerUri, account)

/** The peer's address (number or user@host), or "" when it is the same text as the name. */
internal fun peerAddress(ctx: Context, peerUri: String, account: Account, name: String): String {
    val friendly = Utils.friendlyUri(ctx, peerUri, account)
    val address = if (friendly != name) friendly else Utils.uriUnescape(peerUri.substringAfter(":").substringBefore(";"))
    return if (address == name) "" else address
}

@Composable
internal fun PeerAvatar(peerUri: String, size: Dp) {
    when (val contact = Contact.findContact(peerUri)) {
        is Contact.BaresipContact -> {
            val image = contact.avatarImage
            if (image != null) CustomElements.ImageAvatar(image, size = size)
            else CustomElements.TextAvatar(contact.name, contact.color, size = size)
        }
        is Contact.AndroidContact -> {
            val thumbnail = contact.thumbnailUri
            if (thumbnail != null)
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape)
                )
            else CustomElements.TextAvatar(contact.name, contact.color, size = size)
        }
        null -> Surface(
            modifier = Modifier.size(size),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(size * 0.6f))
            }
        }
    }
}

internal fun day(time: Long): LocalDate =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()

/** "Today", "Yesterday" or the date, as a heading. */
@Composable
internal fun dayLabel(ctx: Context, time: Long): String = when (LocalDate.now().toEpochDay() - day(time).toEpochDay()) {
    0L -> stringResource(R.string.today)
    1L -> DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
    else -> DateUtils.formatDateTime(ctx, time,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL)
}

internal fun sendEmail(ctx: Context, email: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:$email".toUri()))
    } catch (e: Exception) {
        Log.e(TAG, "Failed to start email activity: ${e.message}")
    }
}

private val keyLetters = mapOf(
    '1' to "", '2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO",
    '7' to "PQRS", '8' to "TUV", '9' to "WXYZ", '*' to "", '0' to "+", '#' to ""
)

/** 4×3 phone keypad. A long press on 0 gives '+'. */
@Composable
internal fun Dialpad(
    onKey: (Char) -> Unit,
    modifier: Modifier = Modifier,
    onLongKey: (Char) -> Boolean = { false },
    keySize: Dp = 72.dp
) {
    Column(
        modifier = modifier.widthIn(max = 360.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("123", "456", "789", "*0#").forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { key -> DialKey(key, keyLetters[key] ?: "", keySize, onKey, onLongKey) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialKey(key: Char, letters: String, size: Dp, onKey: (Char) -> Unit, onLongKey: (Char) -> Boolean) {
    val view = LocalView.current
    // The digit and its letters must fit the key: let large system text grow only that far.
    val density = LocalDensity.current
    val fitting = Density(density.density, density.fontScale.coerceAtMost(size / 54.dp))
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .size(width = size * 1.25f, height = size)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onKey(key)
                },
                onLongClick = {
                    if (onLongKey(key)) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    else onKey(key)
                }
            )
    ) {
        CompositionLocalProvider(LocalDensity provides fitting) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(
                    text = key.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                if (letters.isNotEmpty() || key in "1*#")
                    Text(
                        text = letters.ifEmpty { " " },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 0.dp)
                    )
            }
        }
    }
}

package com.tutpro.baresip.plus.custom

// baresip+ M3: full-screen call UI (incoming, outgoing, in call, calls on hold). Actions are
// upstream's: answer(), reject(), Call.hold()/resume()/hangup(), transfer(), videoClick().
// Conference calls fall back to upstream's own CallCard, which handles their extra states.

import android.content.Context
import android.os.SystemClock
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PhoneForwarded
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.AddIcCall
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.navigation.NavController
import com.tutpro.baresip.plus.Api
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.Call
import com.tutpro.baresip.plus.CallCard
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.CustomElements
import com.tutpro.baresip.plus.Log
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.Video
import com.tutpro.baresip.plus.ViewModel
import com.tutpro.baresip.plus.answer
import com.tutpro.baresip.plus.checkLockedAndToast
import com.tutpro.baresip.plus.reject
import com.tutpro.baresip.plus.transfer
import com.tutpro.baresip.plus.videoClick
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.semantics.clearAndSetSemantics

@Composable
internal fun PhoneCallScreen(ctx: Context, navController: NavController, viewModel: ViewModel, aorCalls: List<Call>) {
    if (aorCalls.any { it.conferenceCall }) {
        ConferenceFallback(ctx, viewModel, aorCalls)
        return
    }
    val incoming = aorCalls.firstOrNull { it.status.value == "incoming" }
    // The call in front: the active one, else the newest (all on hold).
    val primary = aorCalls.lastOrNull { !it.callOnHold.value } ?: aorCalls.last()
    var addingCall by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(aorCalls.size) { addingCall = false }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        when {
            incoming != null -> IncomingCall(ctx, incoming)
            addingCall -> PhoneDialer(ctx, viewModel, onClose = { addingCall = false })
            else -> ActiveCall(ctx, viewModel, primary, aorCalls.filter { it !== primary },
                onAddCall = { if (!checkLockedAndToast(ctx)) addingCall = true })
        }
    }
}

private fun hangup(call: Call) {
    if (call.terminated.value) return
    call.terminated.value = true
    Log.d(TAG, "AoR ${call.ua.account.aor} hanging up call ${call.callp}")
    call.hangup(487, "Request Terminated")
}

/** Name, address and avatar of the peer. */
@Composable
private fun PeerHeader(ctx: Context, call: Call, avatarSize: Dp, status: @Composable () -> Unit) {
    val name = remember(call.peerUri) { peerName(ctx, call.peerUri, call.ua.account) }
    val address = remember(call.peerUri, name) { peerAddress(ctx, call.peerUri, call.ua.account, name) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp)) {
        PeerAvatar(call.peerUri, avatarSize)
        Spacer(Modifier.height(20.dp))
        Text(
            name,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (address.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                address,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
        status()
    }
}

@Composable
private fun StatusText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = color)
}

@Composable
private fun CallTimer(call: Call) {
    val start = remember(call.callp, call.callDuration) {
        SystemClock.elapsedRealtime() - call.callDuration * 1000L
    }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(start) {
        while (true) {
            text = DateUtils.formatElapsedTime(((SystemClock.elapsedRealtime() - start) / 1000).coerceAtLeast(0))
            delay(1000)
        }
    }
    StatusText(text)
}

@Composable
private fun AccountLabel(call: Call) {
    Text(
        call.ua.account.text(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** A round action button with its label underneath (answer, decline, hang up). */
@Composable
private fun RoundAction(
    icon: ImageVector,
    label: String,
    container: Color,
    onClick: () -> Unit,
    size: Dp = 72.dp,
    enabled: Boolean = true
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = container,
            contentColor = Color.White,
            modifier = Modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(size * 0.45f)) }
        }
        Spacer(Modifier.height(8.dp))
        FittingLabel(label, Modifier.widthIn(max = 96.dp).clearAndSetSemantics {}, MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun IncomingCall(ctx: Context, call: Call) {
    val video = call.hasVideo()
    val heading: @Composable () -> Unit = {
        AccountLabel(call)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(if (video) R.string.m3_incoming_video_call else R.string.m3_incoming_call),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
    val actions: @Composable () -> Unit = {
        Row(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 32.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RoundAction(Icons.Filled.CallEnd, stringResource(R.string.m3_decline), HangupRed, { reject(call) })
            if (video)
                RoundAction(Icons.Filled.Videocam, stringResource(R.string.m3_answer_video), CallGreen,
                    { answer(ctx, call, true) })
            RoundAction(Icons.Filled.Call, stringResource(R.string.m3_answer), CallGreen, { answer(ctx, call, false) })
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().callInsets()) {
        if (isShort(maxWidth, maxHeight))
            Row(modifier = Modifier.fillMaxSize().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    heading()
                    Spacer(Modifier.height(16.dp))
                    PeerHeader(ctx, call, 88.dp) {}
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { actions() }
            }
        else
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                heading()
                ScrollingCenter(Modifier.weight(1f)) { PeerHeader(ctx, call, 136.dp) {} }
                actions()
            }
    }
}

/** Clear of the system bars and, in landscape, of the camera. */
@Composable
private fun Modifier.callInsets() = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

/** Centres its content in the space the buttons leave, and scrolls it when that is too little,
 *  so that the buttons are never pushed off the screen. */
@Composable
private fun ScrollingCenter(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content
        )
    }
}

/** A toggle in the in-call grid: round tonal button, filled with primary when on. */
@Composable
private fun CallControl(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        FilledTonalIconToggleButton(
            checked = checked,
            onCheckedChange = { onClick() },
            enabled = enabled,
            shape = if (checked) MaterialTheme.shapes.large else CircleShape,
            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier.size(width = 72.dp, height = 64.dp)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(6.dp))
        // The button itself carries the name for screen readers.
        FittingLabel(
            label,
            modifier = Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        )
    }
}

@Composable
private fun ActiveCall(ctx: Context, viewModel: ViewModel, call: Call, others: List<Call>, onAddCall: () -> Unit) {
    val status = call.status.value
    val connected = call.showHangupButton.value
    val micIcon by viewModel.micIcon.collectAsState()
    val muted = micIcon == Icons.Filled.MicOff
    val speakerOn by viewModel.isSpeakerOn.collectAsState()
    var keypadOpen by rememberSaveable(call.callp) { mutableStateOf(false) }
    var showTransfer by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showSecurity by remember { mutableStateOf(false) }
    val isMobile = call.ua.account.isMobile

    // Back closes the keypad, not the app.
    BackHandler(enabled = keypadOpen) { keypadOpen = false }

    // The parts, laid out below: stacked, or side by side when the window is short (landscape).
    val topBar: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) { AccountLabel(call) }
            if (connected && call.securityIconTint.value != -1)
                IconButton(onClick = { if (!checkLockedAndToast(ctx)) showSecurity = true }) {
                    Icon(
                        if (call.securityIconTint.value == R.color.colorTrafficRed) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        stringResource(R.string.m3_secure),
                        tint = colorResource(call.securityIconTint.value)
                    )
                }
            if (connected && !isMobile)
                IconButton(onClick = { showInfo = true }) {
                    Icon(Icons.Outlined.Info, stringResource(R.string.call_info))
                }
        }
    }
    val peer: @Composable (Dp) -> Unit = { avatarSize ->
        PeerHeader(ctx, call, avatarSize) {
            when {
                status == "outgoing" || status == "transferring" -> StatusText(stringResource(R.string.m3_calling))
                call.callOnHold.value -> StatusText(stringResource(R.string.m3_on_hold), MaterialTheme.colorScheme.error)
                call.held -> StatusText(stringResource(R.string.m3_held_by_peer), MaterialTheme.colorScheme.error)
                call.showCallTimer.value -> CallTimer(call)
            }
        }
    }
    val digits: @Composable () -> Unit = {
        Text(
            call.dtmfText.value.text,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
    val hideKeypad: @Composable () -> Unit = {
        TextButton(onClick = { keypadOpen = false }) { Text(stringResource(R.string.m3_hide_keypad)) }
    }
    val controls: @Composable () -> Unit = {
        Column(
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CallControl(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, stringResource(R.string.m3_mute),
                    checked = muted, enabled = connected, onClick = {
                        if (Call.call("connected") == null) return@CallControl
                        val mute = !BaresipService.isMicMuted
                        BaresipService.setMicMute(mute)
                        viewModel.updateMicIcon(if (mute) Icons.Filled.MicOff else Icons.Filled.Mic)
                    })
                if (call.callOnHold.value && others.none { !it.callOnHold.value })
                    CallControl(Icons.Outlined.AddIcCall, stringResource(R.string.m3_add_call),
                        checked = false, onClick = onAddCall)
                else
                    CallControl(Icons.Outlined.Dialpad, stringResource(R.string.m3_keypad),
                        checked = false, enabled = connected && call.dtmfEnabled.value,
                        onClick = { keypadOpen = true })
                CallControl(Icons.AutoMirrored.Outlined.VolumeUp, stringResource(R.string.m3_speaker),
                    checked = speakerOn, onClick = { BaresipService.instance?.toggleSpeakerphone() })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CallControl(Icons.Outlined.Pause,
                    stringResource(if (call.callOnHold.value) R.string.m3_resume else R.string.m3_hold),
                    checked = call.callOnHold.value, enabled = connected, onClick = {
                        if (checkLockedAndToast(ctx)) return@CallControl
                        if (call.callOnHold.value) call.resume() else call.hold()
                    })
                if (!isMobile)
                    CallControl(Icons.AutoMirrored.Outlined.PhoneForwarded,
                        stringResource(if (call.onHoldCall != null) R.string.m3_complete_transfer else R.string.m3_transfer),
                        checked = call.callTransfer.value,
                        enabled = connected && call.transferButtonEnabled.value,
                        onClick = {
                            if (checkLockedAndToast(ctx)) return@CallControl
                            if (call.onHoldCall != null) completeAttendedTransfer(ctx, call)
                            else showTransfer = true
                        })
                if (call.videoIcon.value != Video.NONE)
                    CallControl(Icons.Outlined.Videocam, stringResource(R.string.m3_video),
                        checked = call.videoIcon.value == Video.PENDING,
                        enabled = connected && !call.callOnHold.value && !call.held,
                        onClick = {
                            if (checkLockedAndToast(ctx)) return@CallControl
                            call.videoIcon.value = Video.PENDING
                            videoClick(ctx, call)
                        })
            }
        }
    }
    val hangupButton: @Composable () -> Unit = {
        Surface(
            onClick = { hangup(call) },
            enabled = !call.terminated.value,
            shape = CircleShape,
            color = HangupRed,
            contentColor = Color.White,
            modifier = Modifier.size(width = 96.dp, height = 72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.CallEnd, stringResource(R.string.m3_end_call), Modifier.size(32.dp))
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().callInsets()) {
        if (isShort(maxWidth, maxHeight)) {
            // The peer and the hang-up button stay in place at the left whatever is at the right.
            val keySize = ((maxHeight - 40.dp) / 4).coerceIn(40.dp, 64.dp)
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    topBar()
                    ScrollingCenter(Modifier.weight(1f)) {
                        others.forEach { other -> HeldCallCard(ctx, other) }
                        peer(64.dp)
                        if (keypadOpen) digits()
                    }
                    if (keypadOpen) hideKeypad() else Spacer(Modifier.height(8.dp))
                    hangupButton()
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (keypadOpen)
                        Dialpad(onKey = { sendDtmf(call, it) }, keySize = keySize, modifier = Modifier.padding(horizontal = 24.dp))
                    else controls()
                }
            }
        }
        else
            Column(
                modifier = Modifier.fillMaxSize().padding(top = 8.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                topBar()
                others.forEach { other -> HeldCallCard(ctx, other) }
                ScrollingCenter(Modifier.weight(1f)) { peer(if (keypadOpen) 72.dp else 120.dp) }
                if (keypadOpen) {
                    digits()
                    Spacer(Modifier.height(12.dp))
                    Dialpad(onKey = { sendDtmf(call, it) }, keySize = 60.dp, modifier = Modifier.padding(horizontal = 32.dp))
                    hideKeypad()
                }
                else controls()
                Spacer(Modifier.height(28.dp))
                hangupButton()
            }
    }

    if (showTransfer) TransferDialog(ctx, viewModel, call, onDismiss = { showTransfer = false })
    if (showInfo) CallInfoDialog(ctx, call, onDismiss = { showInfo = false })
    if (showSecurity) SecurityDialog(ctx, call, onDismiss = { showSecurity = false })
}

/** Keeps upstream's DTMF bookkeeping (dtmfText/dtmfTypes) in step with what was sent. */
private fun sendDtmf(call: Call, digit: Char) {
    if (!call.dtmfEnabled.value) return
    Log.d(TAG, "Got DTMF digit '$digit'")
    call.sendDigit(digit)
    val text = call.dtmfText.value.text + digit
    call.dtmfText.value = TextFieldValue(text, selection = TextRange(text.length))
    call.dtmfTypes.value = call.dtmfTypes.value + false
}

/** Upstream's transfer button with a call on hold: connect the two parties. */
private fun completeAttendedTransfer(ctx: Context, call: Call) {
    if (!Api.call_supported(call.callp, Api.REPLACES)) {
        Toast.makeText(ctx, R.string.replaces_not_supported, Toast.LENGTH_LONG).show()
        return
    }
    call.hold()
    if (!call.executeTransfer())
        Toast.makeText(ctx, R.string.transfer_failed, Toast.LENGTH_LONG).show()
}

@Composable
private fun HeldCallCard(ctx: Context, call: Call) {
    val name = remember(call.peerUri) { peerName(ctx, call.peerUri, call.ua.account) }
    Card(
        onClick = {
            if (checkLockedAndToast(ctx)) return@Card
            call.resume()  // holds the current call
        },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PeerAvatar(call.peerUri, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.m3_tap_to_swap), style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.Filled.Pause, null)
        }
    }
}

@Composable
private fun TransferDialog(ctx: Context, viewModel: ViewModel, call: Call, onDismiss: () -> Unit) {
    var destination by remember { mutableStateOf("") }
    var attended by remember { mutableStateOf(false) }

    fun go() {
        var uriText = destination.trim()
        if (uriText.isEmpty()) return
        val uris = Contact.contactUris(uriText)
        fun send(uri: String) =
            transfer(ctx, viewModel, call.ua, if (Utils.isTelNumber(uri)) "tel:$uri" else uri, attended)
        if (uris.size > 1) {
            CustomElements.selectItems.value = uris.map { it.label.ifEmpty { it.uri.substringAfter(":") } }
            CustomElements.selectItemAction.value = { index ->
                send(uris[index].uri)
                CustomElements.showSelectItemDialog.value = false
            }
            CustomElements.showSelectItemDialog.value = true
        }
        else {
            if (uris.size == 1) uriText = uris[0].uri
            send(uriText)
        }
        viewModel.requestHideKeyboard()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = { viewModel.requestHideKeyboard(); onDismiss() },
        icon = { Icon(Icons.AutoMirrored.Outlined.PhoneForwarded, null) },
        title = { Text(stringResource(R.string.call_transfer)) },
        text = {
            Column {
                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.transfer_destination)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !attended, onClick = { attended = false },
                        label = { Text(stringResource(R.string.blind)) })
                    FilterChip(selected = attended, onClick = { attended = true },
                        label = { Text(stringResource(R.string.attended)) })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::go, enabled = destination.isNotBlank()) {
                Text(stringResource(if (attended) R.string.call else R.string.transfer))
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.requestHideKeyboard(); onDismiss() }) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun CallInfoDialog(ctx: Context, call: Call, onDismiss: () -> Unit) {
    // Same figures as upstream's call info button.
    val message = remember {
        val stats = call.stats("audio")
        if (stats.isNotEmpty() && call.startTime != null) {
            val parts = ArrayList(stats.split(","))
            if (parts[2] == "0/0") { parts[2] = "?/?"; parts[3] = "?/?"; parts[4] = "?/?" }
            val codecs = call.audioCodecs().split(',')
            val tx = codecs[0].split("/")
            val rx = codecs[1].split("/")
            "${String.format(ctx.getString(R.string.duration), call.duration())}\n" +
                "${ctx.getString(R.string.codecs)}: → ${tx[0]} ${tx[1]}Hz ${tx[2]}ch /\n" +
                "    ← ${rx[0]} ${rx[1]}Hz ${rx[2]}ch\n" +
                "${String.format(ctx.getString(R.string.rate), parts[0])}\n" +
                "${String.format(ctx.getString(R.string.average_rate), parts[1])}\n" +
                "${ctx.getString(R.string.packets)}: ${parts[2]}\n" +
                "${ctx.getString(R.string.lost)}: ${parts[3]}\n" +
                String.format(ctx.getString(R.string.jitter), parts[4])
        }
        else ctx.getString(R.string.call_info_not_available)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Info, null) },
        title = { Text(stringResource(R.string.call_info)) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } }
    )
}

@Composable
private fun SecurityDialog(ctx: Context, call: Call, onDismiss: () -> Unit) {
    val tint = call.securityIconTint.value
    val message = when (tint) {
        R.color.colorTrafficRed -> R.string.call_not_secure
        R.color.colorTrafficYellow -> R.string.peer_not_verified
        else -> R.string.call_is_secure
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(if (tint == R.color.colorTrafficRed) Icons.Filled.LockOpen else Icons.Filled.Lock, null,
                tint = colorResource(tint))
        },
        title = { Text(stringResource(R.string.m3_secure)) },
        text = { Text(stringResource(message)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
        dismissButton = {
            if (tint == R.color.colorTrafficGreen)
                TextButton(onClick = {
                    if (Api.cmd_exec("zrtp_unverify " + call.zid) != 0)
                        Log.e(TAG, "Command 'zrtp_unverify ${call.zid}' failed")
                    else
                        call.securityIconTint.value = R.color.colorTrafficYellow
                    onDismiss()
                }) { Text(stringResource(R.string.unverify)) }
        }
    )
}

/** Conference calls keep upstream's cards, which handle their extra states. */
@Composable
private fun ConferenceFallback(ctx: Context, viewModel: ViewModel, aorCalls: List<Call>) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            aorCalls.firstOrNull()?.let { AccountLabel(it) }
            Spacer(Modifier.height(12.dp))
            aorCalls.forEach { call -> CallCard(ctx = ctx, viewModel = viewModel, call = call, dialerState = null) }
            CallCard(ctx = ctx, viewModel = viewModel, call = null, dialerState = viewModel.dialerState)
        }
    }
}

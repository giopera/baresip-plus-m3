package com.tutpro.baresip.plus.custom

// baresip+ M3: full-screen call UI (incoming, outgoing, in call, calls on hold). Actions are
// upstream's: answer(), reject(), Call.hold()/resume()/hangup(), transfer(), videoClick().
// The video call screen is in PhoneVideo.kt, the choice of audio output in AudioOutput.kt.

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
import androidx.compose.runtime.produceState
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

@Composable
internal fun PhoneCallScreen(ctx: Context, navController: NavController, viewModel: ViewModel, aorCalls: List<Call>) {
    val incoming = aorCalls.firstOrNull { it.status.value == "incoming" }
    // The call in front: the active one, else the newest (all on hold).
    val primary = aorCalls.lastOrNull { !it.callOnHold.value } ?: aorCalls.last()
    val conference = aorCalls.any { it.conferenceCall }
    var addingCall by rememberSaveable { mutableStateOf(false) }
    // The call put on hold to add another; it goes on if that is given up.
    var heldToAdd by remember { mutableStateOf<Call?>(null) }
    LaunchedEffect(aorCalls.size) { addingCall = false; heldToAdd = null }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        when {
            incoming != null -> IncomingCall(ctx, incoming)
            addingCall -> PhoneDialer(ctx, viewModel, conference = conference, onClose = {
                addingCall = false
                heldToAdd?.let { if (it.callOnHold.value && !it.terminated.value) it.resume() }
                heldToAdd = null
            })
            conference -> ConferenceCall(ctx, viewModel, aorCalls,
                onAddCall = { if (!checkLockedAndToast(ctx)) addingCall = true })
            else -> ActiveCall(ctx, navController, viewModel, primary, aorCalls.filter { it !== primary },
                onAddCall = {
                    if (checkLockedAndToast(ctx)) return@ActiveCall
                    if (!primary.callOnHold.value) {
                        if (!primary.hold()) return@ActiveCall
                        heldToAdd = primary
                    }
                    addingCall = true
                })
        }
    }
}

internal fun hangup(call: Call) {
    if (call.terminated.value) return
    call.terminated.value = true
    Log.d(TAG, "AoR ${call.ua.account.aor} hanging up call ${call.callp}")
    call.hangup(487, "Request Terminated")
}

/** Avatar, name and address of the peer with the [status] below, centred in the space the buttons
 *  leave. When that is too little the avatar gets smaller, and then the rest scrolls, so that the
 *  status stays in view and the buttons are never pushed off the screen. */
@Composable
private fun PeerHeader(
    ctx: Context,
    call: Call,
    avatarSize: Dp,
    modifier: Modifier,
    above: @Composable () -> Unit = {},
    status: @Composable () -> Unit = {}
) {
    val name = remember(call.peerUri) { peerName(ctx, call.peerUri, call.ua.account) }
    val address = remember(call.peerUri, name) { peerAddress(ctx, call.peerUri, call.ua.account, name) }
    val text: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp)) {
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
            Spacer(Modifier.height(8.dp))
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val room = constraints.maxHeight
        SubcomposeLayout(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { limits ->
            val loose = limits.copy(minWidth = 0, minHeight = 0)
            fun measure(slot: String, content: @Composable () -> Unit) = subcompose(slot) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
            }.map { it.measure(loose) }
            val top = measure("above", above)
            val bottom = measure("text", text)
            val size = (room - (top + bottom).sumOf { it.height }).toDp().coerceAtMost(avatarSize)
            val avatar = if (size < 32.dp) emptyList() else measure("avatar") { PeerAvatar(call.peerUri, size) }
            val parts = top + avatar + bottom
            layout(limits.maxWidth, parts.sumOf { it.height }) {
                var y = 0
                parts.forEach { it.place((limits.maxWidth - it.width) / 2, y); y += it.height }
            }
        }
    }
}

/** Whether the other side has put [call] on hold. Upstream keeps that in a plain variable, which
 *  Compose can't watch: look twice a second instead of adding a hook where upstream sets it. */
@Composable
private fun heldByPeer(call: Call): Boolean {
    val held by produceState(call.held, call) {
        while (true) {
            value = call.held
            delay(500)
        }
    }
    return held
}

@Composable
private fun StatusText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = color)
}

@Composable
internal fun CallTimer(call: Call, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    // Upstream sets callDuration when it shows a call, which in a conference is just one of them.
    val start = remember(call.callp, call.callDuration) {
        SystemClock.elapsedRealtime() -
            (call.startTime?.let { System.currentTimeMillis() - it.timeInMillis } ?: (call.callDuration * 1000L))
    }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(start) {
        while (true) {
            text = DateUtils.formatElapsedTime(((SystemClock.elapsedRealtime() - start) / 1000).coerceAtLeast(0))
            delay(1000)
        }
    }
    StatusText(text, color)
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
        if (call.callUri2.value != "")  // forwarded to us by someone else
            Text(
                "${call.callUriLabel2.value} ${call.callUri2.value}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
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
                PeerHeader(ctx, call, 88.dp, Modifier.weight(1f).fillMaxHeight(), above = {
                    heading()
                    Spacer(Modifier.height(16.dp))
                })
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { actions() }
            }
        else
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                heading()
                PeerHeader(ctx, call, 136.dp, Modifier.weight(1f))
                actions()
            }
    }
}

/** Clear of the system bars and, in landscape, of the camera. */
@Composable
internal fun Modifier.callInsets() = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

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
            modifier = Modifier.size(width = 72.dp, height = 56.dp)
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

private class Control(
    val icon: ImageVector,
    val label: String,
    val checked: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/** The in-call buttons, three in a row. */
@Composable
private fun ControlGrid(controls: List<Control>) {
    Column(
        modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        controls.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { c -> CallControl(c.icon, c.label, c.checked, c.onClick, c.enabled) }
                if (controls.size > 3) repeat(3 - row.size) { Spacer(Modifier.width(96.dp)) }
            }
        }
    }
}

@Composable
private fun muteControl(viewModel: ViewModel, enabled: Boolean): Control {
    val micIcon by viewModel.micIcon.collectAsState()
    val muted = micIcon == Icons.Filled.MicOff
    return Control(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, stringResource(R.string.m3_mute),
        checked = muted, enabled = enabled) { toggleMute(viewModel) }
}

internal fun toggleMute(viewModel: ViewModel) {
    if (Call.call("connected") == null) return
    val mute = !BaresipService.isMicMuted
    BaresipService.setMicMute(mute)
    viewModel.updateMicIcon(if (mute) Icons.Filled.MicOff else Icons.Filled.Mic)
}

/** Speaker on/off or, with a headset or Bluetooth around, the current output and a list. */
@Composable
private fun audioControl(ctx: Context, call: Call, outputs: AudioOutputs, openList: () -> Unit): Control {
    val current = outputs.current
    val choice = outputs.all.size > 2 && current != null
    return Control(
        if (choice) current.kind.icon else OutputKind.SPEAKER.icon,
        stringResource(if (choice) current.kind.label else R.string.m3_speaker),
        checked = current?.kind == OutputKind.SPEAKER
    ) { audioClick(ctx, call, outputs, openList) }
}

/** Upstream records calls when that was switched on before the call. */
@Composable
private fun RecordingNote() {
    if (!BaresipService.isRecOn) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Icon(Icons.Filled.FiberManualRecord, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.m3_recording), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HangupButton(enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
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

@Composable
private fun ActiveCall(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    call: Call,
    others: List<Call>,
    onAddCall: () -> Unit
) {
    val state = call.status.value
    val connected = call.showHangupButton.value
    val outputs by audioOutputs(ctx, call)
    var showOutputs by remember { mutableStateOf(false) }
    var keypadOpen by rememberSaveable(call.callp) { mutableStateOf(false) }
    var showTransfer by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showSecurity by remember { mutableStateOf(false) }
    val isMobile = call.ua.account.isMobile
    val held = heldByPeer(call)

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
    val digits: @Composable () -> Unit = {
        Text(
            call.dtmfText.value.text,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
    val status: @Composable () -> Unit = {
        when {
            state == "outgoing" || state == "transferring" -> StatusText(stringResource(R.string.m3_calling))
            call.callOnHold.value -> StatusText(stringResource(R.string.m3_on_hold), MaterialTheme.colorScheme.error)
            held -> StatusText(stringResource(R.string.m3_held_by_peer), MaterialTheme.colorScheme.error)
            call.showCallTimer.value -> CallTimer(call)
        }
        if (connected && !isMobile) RecordingNote()
    }
    val hideKeypad: @Composable () -> Unit = {
        TextButton(onClick = { keypadOpen = false }) { Text(stringResource(R.string.m3_hide_keypad)) }
    }
    val controls: @Composable () -> Unit = {
        val contact = Contact.findContact(call.peerUri)
        ControlGrid(buildList {
            add(muteControl(viewModel, connected))
            add(Control(Icons.Outlined.Dialpad, stringResource(R.string.m3_keypad),
                enabled = connected && !call.callOnHold.value && call.dtmfEnabled.value) { keypadOpen = true })
            add(audioControl(ctx, call, outputs) { showOutputs = true })
            add(Control(Icons.Outlined.Pause,
                stringResource(if (call.callOnHold.value) R.string.m3_resume else R.string.m3_hold),
                checked = call.callOnHold.value, enabled = connected) {
                if (checkLockedAndToast(ctx)) return@Control
                if (call.callOnHold.value) call.resume() else call.hold()
            })
            if (!isMobile)
                add(Control(Icons.Outlined.Videocam, stringResource(R.string.m3_video),
                    checked = call.videoIcon.value == Video.PENDING,
                    enabled = connected && call.videoIcon.value != Video.NONE && !call.callOnHold.value && !held) {
                    if (checkLockedAndToast(ctx)) return@Control
                    call.videoIcon.value = Video.PENDING
                    videoClick(ctx, call)
                })
            add(Control(Icons.Outlined.AddIcCall, stringResource(R.string.m3_add_call),
                enabled = connected && others.isEmpty(), onClick = onAddCall))
            if (!isMobile)
                add(Control(Icons.AutoMirrored.Outlined.PhoneForwarded,
                    stringResource(if (call.onHoldCall != null) R.string.m3_complete_transfer else R.string.m3_transfer),
                    checked = call.callTransfer.value,
                    enabled = connected && call.transferButtonEnabled.value) {
                    if (checkLockedAndToast(ctx)) return@Control
                    if (call.onHoldCall != null) completeAttendedTransfer(ctx, call)
                    else showTransfer = true
                })
            add(Control(Icons.AutoMirrored.Outlined.Chat, stringResource(R.string.m3_message)) {
                if (!checkLockedAndToast(ctx)) openChat(navController, call.ua.account, call.peerUri)
            })
            add(Control(if (contact != null) Icons.Outlined.Person else Icons.Outlined.PersonAddAlt,
                stringResource(if (contact != null) R.string.m3_contact else R.string.add_contact)) {
                if (checkLockedAndToast(ctx)) return@Control
                navController.navigate(
                    if (contact != null) "contact/${Uri.encode(contact.name())}/old"
                    else "contact/${Uri.encode(Utils.sipToTel(call.peerUri))}/new"
                )
            })
        })
    }
    val hangupButton: @Composable () -> Unit = {
        HangupButton(enabled = !call.terminated.value) { hangup(call) }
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
                    PeerHeader(ctx, call, 64.dp, Modifier.weight(1f),
                        above = { if (!keypadOpen) others.forEach { other -> HeldCallCard(ctx, other) } }) {
                        // No room for both.
                        if (keypadOpen && call.dtmfText.value.text.isNotEmpty()) digits() else status()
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
                PeerHeader(ctx, call, if (keypadOpen) 72.dp else 120.dp, Modifier.weight(1f), status = status)
                if (keypadOpen) {
                    digits()
                    Spacer(Modifier.height(12.dp))
                    Dialpad(onKey = { sendDtmf(call, it) }, keySize = 60.dp, modifier = Modifier.padding(horizontal = 32.dp))
                    hideKeypad()
                }
                else controls()
                Spacer(Modifier.height(24.dp))
                hangupButton()
            }
    }

    if (showOutputs) AudioOutputSheet(ctx, call, outputs, onDismiss = { showOutputs = false })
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
                Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    remember(destination) { suggestions(destination, call.ua.account) }
                        .filter { it.uri != destination }.forEach { s ->
                            ListItem(
                                modifier = Modifier.clickable { destination = s.uri },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { PeerAvatar(s.uri, 36.dp) },
                                headlineContent = { SuggestionName(s) },
                                supportingContent = { SuggestionAddress(s) }
                            )
                        }
                }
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
internal fun CallInfoDialog(ctx: Context, call: Call, video: Boolean = false, onDismiss: () -> Unit) {
    // Same figures as upstream's call info buttons.
    val message = remember {
        // Without video statistics call_stats() (baresip.c) returns whatever was in memory: don't
        // ask while there is no video, and accept only figures.
        val stats = (if (video && !call.videoEnabled()) "" else call.stats(if (video) "video" else "audio"))
            .takeIf { Regex("[-0-9./,]+").matches(it) && it.count { c -> c == ',' } >= 4 } ?: ""
        if (video && stats.isNotEmpty()) {
            val parts = stats.split(",")
            "${String.format(ctx.getString(R.string.duration), call.duration())}\n" +
                "${ctx.getString(R.string.codecs)}: ${call.videoCodecs().split(',').take(2).joinToString("/")}\n" +
                "${String.format(ctx.getString(R.string.rate), parts[0])}\n" +
                "${String.format(ctx.getString(R.string.average_rate), parts[1])}\n" +
                "${String.format(ctx.getString(R.string.jitter), parts[4])}\n" +
                "${ctx.getString(R.string.packets)}: ${parts[2]}\n" +
                "${ctx.getString(R.string.lost)}: ${parts[3]}"
        }
        else if (!video && stats.isNotEmpty() && call.startTime != null) {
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
internal fun SecurityDialog(ctx: Context, call: Call, onDismiss: () -> Unit) {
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

/** A conference: everyone in it, each with a hang-up button, and one to end it all. */
@Composable
private fun ConferenceCall(ctx: Context, viewModel: ViewModel, calls: List<Call>, onAddCall: () -> Unit) {
    val first = calls.first()
    val connected = calls.any { it.status.value == "connected" }
    val outputs by audioOutputs(ctx, first)
    var showOutputs by remember { mutableStateOf(false) }

    val participants: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                AccountLabel(first)
                Text(stringResource(R.string.m3_conference_call), style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                if (connected) RecordingNote()
            }
            calls.forEach { call -> Participant(ctx, call) }
        }
    }
    val controls: @Composable () -> Unit = {
        ControlGrid(listOf(
            muteControl(viewModel, connected),
            audioControl(ctx, first, outputs) { showOutputs = true },
            Control(Icons.Outlined.PersonAddAlt, stringResource(R.string.m3_add_participant),
                // One at a time: upstream's dialer stays off until the last one called has answered.
                enabled = calls.all { it.status.value == "connected" }, onClick = onAddCall)
        ))
    }
    val end: @Composable () -> Unit = {
        HangupButton(enabled = calls.any { !it.terminated.value }) {
            // One at a time: ConnectionService drops a hang-up within 500 ms of the one before,
            // and that call could then not be ended any more.
            viewModel.viewModelScope.launch {
                calls.forEach { hangup(it); delay(700) }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().callInsets()) {
        if (isShort(maxWidth, maxHeight))
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                participants(Modifier.weight(1f).fillMaxHeight())
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    controls()
                    Spacer(Modifier.height(24.dp))
                    end()
                }
            }
        else
            Column(
                modifier = Modifier.fillMaxSize().padding(top = 8.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                participants(Modifier.weight(1f).widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                controls()
                Spacer(Modifier.height(24.dp))
                end()
            }
    }

    if (showOutputs) AudioOutputSheet(ctx, first, outputs, onDismiss = { showOutputs = false })
}

@Composable
private fun Participant(ctx: Context, call: Call) {
    val name = remember(call.peerUri) { peerName(ctx, call.peerUri, call.ua.account) }
    val held = heldByPeer(call)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PeerAvatar(call.peerUri, 48.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                when {
                    call.status.value != "connected" -> StatusText(stringResource(R.string.m3_calling))
                    held -> StatusText(stringResource(R.string.m3_held_by_peer), MaterialTheme.colorScheme.error)
                    else -> CallTimer(call)
                }
            }
            val end = stringResource(R.string.m3_end_call)
            IconButton(onClick = { hangup(call) }, enabled = !call.terminated.value) {
                Icon(Icons.Filled.CallEnd, "$end: $name", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

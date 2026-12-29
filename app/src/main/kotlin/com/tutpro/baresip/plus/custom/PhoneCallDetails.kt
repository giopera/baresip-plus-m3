// baresip+ M3: the calls behind one row of the history, under upstream's "call_details" route.
// recordingFile() repeats how upstream's Duration() (CallDetailsScreen.kt) finds and merges the
// two halves of a recording, which is inside a click handler there and can't be called.
package com.tutpro.baresip.plus.custom

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.text.format.DateUtils
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.CALL_DOWN_BLUE
import com.tutpro.baresip.plus.CALL_DOWN_GREEN
import com.tutpro.baresip.plus.CALL_DOWN_RED
import com.tutpro.baresip.plus.CALL_MISSED_IN
import com.tutpro.baresip.plus.CALL_UP_GREEN
import com.tutpro.baresip.plus.CALL_UP_RED
import com.tutpro.baresip.plus.CallHistory
import com.tutpro.baresip.plus.CallRow
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.ViewModel
import com.tutpro.baresip.plus.callDetailsScreenRoute
import com.tutpro.baresip.plus.callTint
import com.tutpro.baresip.plus.callUp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun NavGraphBuilder.customCallDetailsScreenRoute(navController: NavController, viewModel: ViewModel) {
    if (!PHONE_UI) return callDetailsScreenRoute(navController, viewModel)
    composable("call_details") {
        val row = remember { viewModel.consumeSelectedCallRow() }
        val account = remember { row?.let { Account.ofAor(it.aor) } }
        if (row == null || account == null) LaunchedEffect(Unit) { navController.navigateUp() }
        else CallDetailsScreen(navController, viewModel, account, row)
    }
}

/** Arrow for a call's direction and result. */
@Composable
internal fun CallArrow(direction: Int, description: String?, modifier: Modifier = Modifier) = Icon(
    imageVector = when {
        direction == CALL_MISSED_IN -> Icons.AutoMirrored.Filled.CallMissed
        callUp(direction) -> Icons.AutoMirrored.Filled.CallMade
        else -> Icons.AutoMirrored.Filled.CallReceived
    },
    contentDescription = description,
    // Upstream's yellow for missed calls and its green are hard to see on a light background.
    tint = when {
        direction == CALL_MISSED_IN -> MaterialTheme.colorScheme.error
        direction in listOf(CALL_UP_GREEN, CALL_DOWN_GREEN) && !BaresipService.colorblind &&
            MaterialTheme.colorScheme.surface.luminance() > 0.5f -> CallGreen
        else -> colorResource(callTint(direction))
    },
    modifier = modifier
)

@Composable
private fun CallDetailsScreen(navController: NavController, viewModel: ViewModel, account: Account, row: CallRow) {
    val ctx = LocalContext.current
    val calls = remember { row.details.toMutableStateList() }
    var delete by remember { mutableStateOf<CallRow.Details?>(null) }
    // The call whose recording plays; only one at a time.
    var playing by remember { mutableStateOf<CallRow.Details?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { BackBar(navController, stringResource(R.string.call_details)) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                item { Peer(ctx, navController, viewModel, account, row.peerUri) }
                items(calls) { call ->
                    CallItem(
                        ctx, call,
                        playing = playing === call,
                        onPlay = { playing = if (playing === call) null else call },
                        onStopped = { if (playing === call) playing = null },
                        onDelete = { delete = call }
                    )
                }
            }
        }
    }

    delete?.let { call ->
        ConfirmDelete(stringResource(R.string.delete_call_alert), onDismiss = { delete = null }) {
            if (playing === call) playing = null
            CallHistory.remove(call.startTime, call.stopTime)
            calls.remove(call)
            if (calls.isEmpty()) navController.navigateUp()
        }
    }
}

@Composable
private fun Peer(ctx: Context, navController: NavController, viewModel: ViewModel, account: Account, peerUri: String) {
    val contacts = BaresipService.contacts
    val name = remember(peerUri, contacts) { peerName(ctx, peerUri, account) }
    val address = remember(peerUri, name) { peerAddress(ctx, peerUri, account, name) }
    val contact = remember(peerUri, contacts) { Contact.findContact(peerUri) }
    val known = !peerUri.contains("anonymous") && peerUri != stringResource(R.string.unknown)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PeerAvatar(peerUri, 96.dp)
        Spacer(Modifier.height(16.dp))
        Text(name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (address.isNotEmpty())
            Text(address, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (known) {
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                ActionButton(Icons.Outlined.Call, stringResource(R.string.call)) {
                    callPeer(ctx, viewModel, account, peerUri)
                }
                if (!account.isMobile)
                    ActionButton(Icons.Outlined.Videocam, stringResource(R.string.m3_video)) {
                        callPeer(ctx, viewModel, account, peerUri, "video call")
                    }
                chatUri(account, peerUri)?.let { uri ->
                    ActionButton(Icons.AutoMirrored.Outlined.Chat, stringResource(R.string.m3_message)) {
                        if (mobileReady(ctx, account)) openChat(navController, account, uri)
                    }
                }
                if (contact != null)
                    ActionButton(Icons.Outlined.PersonOutline, stringResource(R.string.m3_contact)) {
                        navController.navigate("contact/${Uri.encode(contact.name())}/old")
                    }
                else
                    ActionButton(Icons.Outlined.PersonAddAlt, stringResource(R.string.add_contact)) {
                        navController.navigate("contact/${Uri.encode(Utils.sipToTel(peerUri))}/new")
                    }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CallItem(
    ctx: Context,
    call: CallRow.Details,
    playing: Boolean,
    onPlay: () -> Unit,
    onStopped: () -> Unit,
    onDelete: () -> Unit
) {
    val result = stringResource(when (call.direction) {
        CALL_DOWN_GREEN, CALL_UP_GREEN -> R.string.call_answered
        CALL_DOWN_BLUE -> R.string.call_answered_elsewhere
        CALL_DOWN_RED, CALL_UP_RED -> R.string.call_rejected
        else -> R.string.call_missed
    })
    // As upstream: a call without times of its own shows when it ended.
    val start = call.startTime?.takeIf { call.direction != CALL_DOWN_BLUE }
    val seconds = start?.let { (call.stopTime.timeInMillis - it.timeInMillis) / 1000 }
    val time = DateUtils.formatDateTime(ctx, (start ?: call.stopTime).timeInMillis,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)
    val kind = stringResource(if (callUp(call.direction)) R.string.m3_outgoing else R.string.m3_incoming)

    Column {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { CallArrow(call.direction, kind) },
            headlineContent = { Text(result) },
            supportingContent = {
                Text(if (seconds == null) time else "$time · ${DateUtils.formatElapsedTime(seconds)}")
            },
            trailingContent = {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, stringResource(R.string.delete) + ": " + time)
                }
            }
        )
        if (call.recorded()) Recording(ctx, call, playing, onPlay, onStopped)
    }
}

/** Play or stop, how far it is, and save as a file. */
@Composable
private fun Recording(ctx: Context, call: CallRow.Details, playing: Boolean, onPlay: () -> Unit, onStopped: () -> Unit) {
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-wav")) { target ->
        if (target != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                try {
                    recordingFile(call)?.inputStream()?.use { input ->
                        ctx.contentResolver.openOutputStream(target)?.use { input.copyTo(it) }
                    } != null
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to save recording: $e")
                    false
                }
            }
            Toast.makeText(ctx, if (saved) R.string.recording_saved else R.string.error, Toast.LENGTH_SHORT).show()
        }
    }

    if (playing)
        LaunchedEffect(call) {
            val file = withContext(Dispatchers.IO) { recordingFile(call) }
            val player = MediaPlayer()
            try {
                if (file == null) throw java.io.FileNotFoundException("no recording")
                player.setAudioAttributes(
                    AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA).build()
                )
                file.inputStream().use { player.setDataSource(it.fd) }
                withContext(Dispatchers.IO) { player.prepare() }
                player.start()
                while (player.isPlaying) {
                    progress = player.currentPosition.toFloat() / player.duration.coerceAtLeast(1)
                    delay(100)
                }
                onStopped()
            } catch (e: java.io.IOException) {
                Log.e(TAG, "Playback failed: $e")
                Toast.makeText(ctx, R.string.error, Toast.LENGTH_SHORT).show()
                onStopped()
            } finally {
                // Also when stopped by the button or by leaving the screen.
                progress = 0f
                player.release()
            }
        }

    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 44.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPlay) {
            Icon(
                if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                stringResource(if (playing) R.string.stop else R.string.m3_play_recording),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            drawStopIndicator = {}  // a dot at the end looks like a position when nothing plays
        )
        IconButton(onClick = {
            call.recording.firstOrNull { it.isNotEmpty() }?.let { saver.launch(File(it).name) }
        }) {
            Icon(Icons.Outlined.SaveAlt, stringResource(R.string.save_recording))
        }
    }
}

/** The recording as one file. A call is recorded in two, one for each side: they are merged
 *  the first time, unless upstream's service has done so already. */
private fun recordingFile(call: CallRow.Details): File? {
    val first = call.recording.getOrNull(0).orEmpty()
    val second = call.recording.getOrNull(1).orEmpty()
    if (first.isEmpty()) return null
    val fileIn = File(first)
    if (second.isEmpty()) return fileIn.takeIf { it.exists() }
    val fileOut = File(second)
    val merged = File(BaresipService.filesPath + "/recordings",
        "merged_${fileIn.nameWithoutExtension}_${fileOut.nameWithoutExtension}.wav")
    val halves = fileIn.exists()
    if (!merged.exists() && !(halves && Utils.mergeWavFiles(fileIn, fileOut, merged))) return null
    call.recording = listOf(merged.absolutePath, "")
    if (halves) {
        fileIn.delete()
        fileOut.delete()
        CallHistory.save()
    }
    return merged
}

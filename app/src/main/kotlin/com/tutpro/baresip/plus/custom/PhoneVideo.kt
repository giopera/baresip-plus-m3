package com.tutpro.baresip.plus.custom

// baresip+ M3: the video call screen. Takes the place of upstream's VideoLayout() (MainScreen.kt),
// with the same picture view and the same actions behind its buttons: when upstream changes those,
// change them here too.

import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.content.Context
import android.media.MediaActionSound
import android.media.MediaScannerConnection
import android.os.Build
import android.util.Log
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tutpro.baresip.plus.Api
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.Call
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.UserAgent
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.Video
import com.tutpro.baresip.plus.VideoView
import com.tutpro.baresip.plus.ViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Behind buttons and text, so that they can be read over any picture. */
private val Scrim = Color.Black.copy(alpha = 0.6f)

/** The video mode to answer [call] with; Call.answer() asks. VIDMODE_OFF, as upstream has it for an
 *  answer without video, makes baresip drop the video part, and then video can't be added during the
 *  call. So keep it, switched off: nothing is sent or received until
 *  videoClick() switches it on. */
internal fun answerMode(call: Call, video: Boolean): Int {
    if (!video) {
        call.setMediaDirection(Api.SDP_SENDRECV, Api.SDP_INACTIVE)
        call.disableVideoStream(true)
    }
    return Api.VIDMODE_ON
}

@Composable
internal fun PhoneVideo(ctx: Context, viewModel: ViewModel, onCloseVideo: () -> Unit) {
    LocalSoftwareKeyboardController.current?.hide()

    var front by remember { mutableStateOf(BaresipService.isCameraFront) }
    val micIcon by viewModel.micIcon.collectAsState()
    val muted = micIcon == Icons.Filled.MicOff
    val camera = remember { Utils.isCameraAvailable(ctx) }
    var call by remember { mutableStateOf<Call?>(null) }
    val outputs by audioOutputs(ctx, call)
    var showControls by remember { mutableStateOf(true) }
    var showOutputs by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showSecurity by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        call = UserAgent.ofAor(viewModel.selectedAor.value)?.currentCall()
        call?.let { if (it.videoEnabled() && camera) it.setVideoSource(front) }
    }

    fun switchCamera() {
        val c = call ?: return
        if (c.setVideoSource(!front) != 0) Log.w(TAG, "Failed to switch camera")
        else {
            front = !front
            BaresipService.isCameraFront = front
        }
    }

    fun stopVideo() {
        call?.setVideoDirection(Api.SDP_INACTIVE)
        call?.videoIcon?.value = Video.OFF
        onCloseVideo()
    }

    fun endCall() {
        val c = call ?: return
        if (c.terminated.value) return
        if (!camera) c.setVideoDirection(Api.SDP_INACTIVE)
        hangup(c)
        onCloseVideo()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize().callInsets(),
            factory = { context ->
                VideoView(context).surfaceView.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            }
        )
        // A tap on the picture hides or shows the buttons.
        Box(
            modifier = Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.m3_show_buttons)
            ) { showControls = !showControls }
        )

        AnimatedVisibility(showControls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize().callInsets().padding(16.dp)) {
                val wide = maxWidth > maxHeight
                Row(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        call?.let { c ->
                            Surface(shape = CircleShape, color = Scrim, contentColor = Color.White) {
                                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                                    Text(
                                        peerName(ctx, c.peerUri, c.ua.account),
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    // Not showCallTimer: upstream leaves it off when a call starts with video.
                                    if (c.status.value == "connected") CallTimer(c, Color.White)
                                }
                            }
                        }
                    }
                    call?.let { c ->
                        val tint = c.securityIconTint.value
                        if (tint != -1)
                            VideoButton(
                                if (tint == R.color.colorTrafficRed) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                stringResource(R.string.m3_secure), tint = colorResource(tint)
                            ) { showSecurity = true }
                    }
                    if (Build.VERSION.SDK_INT >= 29 || Utils.checkPermissions(ctx, arrayOf(WRITE_EXTERNAL_STORAGE)))
                        VideoButton(Icons.Outlined.PhotoCamera, stringResource(R.string.m3_snapshot)) { snapshot(ctx) }
                    VideoButton(Icons.Outlined.Info, stringResource(R.string.call_info)) { showInfo = call != null }
                }

                Row(
                    // In landscape on the left, clear of one's own picture at the bottom right.
                    modifier = Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter)
                        .widthIn(max = if (wide) 400.dp else 480.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VideoButton(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        stringResource(R.string.m3_mute), checked = muted, large = true) { toggleMute(viewModel) }
                    val current = outputs.current
                    val choice = outputs.all.size > 2 && current != null
                    VideoButton(
                        if (choice) current.kind.icon else OutputKind.SPEAKER.icon,
                        if (choice) current.label() else stringResource(R.string.m3_speaker),
                        checked = current?.kind == OutputKind.SPEAKER, large = true
                    ) { audioClick(ctx, call, outputs) { showOutputs = true } }
                    if (camera)
                        VideoButton(Icons.Outlined.Cameraswitch, stringResource(R.string.m3_switch_camera),
                            large = true) { switchCamera() }
                    VideoButton(Icons.Outlined.VideocamOff, stringResource(R.string.m3_stop_video),
                        large = true) { stopVideo() }
                    VideoButton(Icons.Filled.CallEnd, stringResource(R.string.m3_end_call),
                        large = true, container = HangupRed) { endCall() }
                }
            }
        }
    }

    call?.let { c ->
        if (showOutputs) AudioOutputSheet(ctx, c, outputs, onDismiss = { showOutputs = false })
        if (showInfo) CallInfoDialog(ctx, c, video = true, onDismiss = { showInfo = false })
        if (showSecurity) SecurityDialog(ctx, c, onDismiss = { showSecurity = false })
    }
}

/** A round button over the picture; [checked] is null for a plain action. */
@Composable
private fun VideoButton(
    icon: ImageVector,
    label: String,
    checked: Boolean? = null,
    large: Boolean = false,
    container: Color = Scrim,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val on = checked == true
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (on) Color.White else container,
        contentColor = if (on) Color.Black else Color.White,
        modifier = Modifier.size(if (large) 56.dp else 48.dp)
            .then(if (checked == null) Modifier else Modifier.semantics { toggleableState = ToggleableState(checked) })
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (tint != null) Icon(icon, label, tint = tint) else Icon(icon, label)
        }
    }
}

/** Upstream's snapshot button: saves the picture received. */
private fun snapshot(ctx: Context) {
    val name = "IMG_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
    val path = Utils.screenshotsPath(name)
    if (Api.cmd_exec("snapshot_recv $path") != 0)
        Log.e(TAG, "Command 'snapshot_recv $path' failed")
    else {
        MediaActionSound().play(MediaActionSound.SHUTTER_CLICK)
        MediaScannerConnection.scanFile(ctx, arrayOf(path), null, null)
    }
}

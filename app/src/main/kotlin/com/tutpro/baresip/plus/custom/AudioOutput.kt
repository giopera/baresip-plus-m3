package com.tutpro.baresip.plus.custom

// baresip+ M3: choice of where the call is heard: phone, speaker, headset or Bluetooth.
// Upstream only knows "speaker on or off" and leaves the rest to Android. This follows the same
// three ways its BaresipService.ensureCommunicationMode() uses to route the sound, and keeps its
// speakerPhone flag right, so the two don't work against each other.

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.telecom.CallAudioState
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.Call
import com.tutpro.baresip.plus.ConnectionService
import com.tutpro.baresip.plus.InCallService
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.ServiceEvent
import com.tutpro.baresip.plus.TAG
import kotlinx.coroutines.delay

internal enum class OutputKind(val icon: ImageVector, val label: Int) {
    PHONE(Icons.Outlined.PhoneInTalk, R.string.m3_output_phone),
    SPEAKER(Icons.AutoMirrored.Outlined.VolumeUp, R.string.m3_speaker),
    HEADSET(Icons.Outlined.Headset, R.string.m3_output_headset),
    BLUETOOTH(Icons.Outlined.Bluetooth, R.string.m3_output_bluetooth)
}

/** One place the call can be heard. [name] is the device's own name, for Bluetooth and USB. */
internal data class AudioOutput(val id: String, val kind: OutputKind, val name: String? = null)

internal data class AudioOutputs(val all: List<AudioOutput>, val current: AudioOutput?)

internal object AudioRouter {

    // Without Telecom, upstream drops the chosen device each time it re-applies "speaker off"
    // (after hold or resume, for example). These bring the choice back while the same devices
    // are there; once one comes or goes, Android's own choice counts again.
    private var wanted: String? = null
    private var wantedAmong: Set<String> = emptySet()

    /** The two ways Android's Telecom offers the outputs: as the default phone app, and for the
     *  app's own calls. Null when neither is in use. */
    @Suppress("DEPRECATION")
    private class Telecom(
        val state: CallAudioState,
        val setRoute: (Int) -> Unit,
        val setBluetooth: (BluetoothDevice) -> Unit
    )

    @Suppress("DEPRECATION")
    private fun telecom(call: Call?): Telecom? {
        InCallService.instance?.let { s ->
            s.callAudioState?.let { return Telecom(it, s::setAudioRoute, s::requestBluetoothAudio) }
        }
        val connection = call?.let { ConnectionService.connections[it.callp] }
            ?: ConnectionService.connections.values.firstOrNull() ?: return null
        return connection.callAudioState?.let {
            Telecom(it, connection::setAudioRoute, connection::requestBluetoothAudio)
        }
    }

    fun outputs(ctx: Context, call: Call?): AudioOutputs {
        telecom(call)?.let { return telecomOutputs(it.state) }
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= 31) {
            val all = am.availableCommunicationDevices.mapNotNull(::output).distinctBy { it.id }
            val current = am.communicationDevice?.let(::output)
            return AudioOutputs(all, all.find { it.id == current?.id })
        }
        @Suppress("DEPRECATION")
        return AudioOutputs(listOf(PHONE, SPEAKER), if (am.isSpeakerphoneOn) SPEAKER else PHONE)
    }

    @Suppress("DEPRECATION")
    private fun telecomOutputs(state: CallAudioState): AudioOutputs {
        fun has(route: Int) = state.supportedRouteMask and route != 0
        val headset = AudioOutput("headset", OutputKind.HEADSET)
        val bluetooth = state.supportedBluetoothDevices.map { it.output() }
            .ifEmpty { listOf(AudioOutput("bluetooth", OutputKind.BLUETOOTH)) }
        val all = buildList {
            if (has(CallAudioState.ROUTE_EARPIECE)) add(PHONE)
            if (has(CallAudioState.ROUTE_WIRED_HEADSET)) add(headset)
            if (has(CallAudioState.ROUTE_SPEAKER)) add(SPEAKER)
            if (has(CallAudioState.ROUTE_BLUETOOTH)) addAll(bluetooth)
        }
        val current = when (state.route) {
            CallAudioState.ROUTE_SPEAKER -> SPEAKER
            CallAudioState.ROUTE_WIRED_HEADSET -> headset
            CallAudioState.ROUTE_BLUETOOTH ->
                state.activeBluetoothDevice?.output() ?: bluetooth.first()
            else -> PHONE
        }
        return AudioOutputs(all, all.find { it.id == current.id })
    }

    fun select(ctx: Context, call: Call?, output: AudioOutput) {
        Log.d(TAG, "Audio output ${output.kind} chosen")
        val speaker = output.kind == OutputKind.SPEAKER
        // First, as upstream re-applies this flag whenever the call changes.
        if (BaresipService.speakerPhone != speaker) {
            BaresipService.speakerPhone = speaker
            BaresipService.postServiceEvent(
                ServiceEvent("speaker update,$speaker", arrayListOf(0L, 0L), System.nanoTime())
            )
        }
        telecom(call)?.let { return selectTelecom(it, output) }
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= 31) {
            wanted = output.id
            wantedAmong = outputs(ctx, call).all.map { it.id }.toSet()
            setDevice(am, output.id)
        }
        else
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speaker
    }

    @Suppress("DEPRECATION")
    private fun selectTelecom(telecom: Telecom, output: AudioOutput) {
        when (output.kind) {
            OutputKind.PHONE -> telecom.setRoute(CallAudioState.ROUTE_EARPIECE)
            OutputKind.SPEAKER -> telecom.setRoute(CallAudioState.ROUTE_SPEAKER)
            OutputKind.HEADSET -> telecom.setRoute(CallAudioState.ROUTE_WIRED_HEADSET)
            OutputKind.BLUETOOTH -> {
                val device = telecom.state.supportedBluetoothDevices.find { it.address == output.id }
                if (device != null) telecom.setBluetooth(device)
                else telecom.setRoute(CallAudioState.ROUTE_BLUETOOTH)
            }
        }
    }

    /** See [wanted]. */
    fun keep(ctx: Context, call: Call?, now: AudioOutputs) {
        val id = wanted ?: return
        if (Build.VERSION.SDK_INT < 31 || telecom(call) != null) return
        val chosenSpeaker = now.all.find { it.id == id }?.kind == OutputKind.SPEAKER
        if (now.all.map { it.id }.toSet() != wantedAmong || chosenSpeaker != BaresipService.speakerPhone)
            wanted = null
        else if (now.current?.id != id)
            setDevice(ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager, id)
    }

    fun forget() { wanted = null }

    private fun setDevice(am: AudioManager, id: String) {
        if (Build.VERSION.SDK_INT < 31) return
        val device = am.availableCommunicationDevices.find { output(it)?.id == id } ?: return
        if (!am.setCommunicationDevice(device)) Log.w(TAG, "Could not use audio device type ${device.type}")
    }

    private fun output(device: AudioDeviceInfo): AudioOutput? {
        val name = device.productName?.toString()?.takeIf { it.isNotBlank() && it != Build.MODEL }
        return when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> PHONE
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> SPEAKER
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                AudioOutput("headset", OutputKind.HEADSET)
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE ->
                AudioOutput("usb:${device.id}", OutputKind.HEADSET, name)
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_HEARING_AID ->
                AudioOutput("bt:${device.id}", OutputKind.BLUETOOTH, name)
            else -> null
        }
    }

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.output(): AudioOutput {
        // The name needs a permission the user may have refused.
        val name = try { if (Build.VERSION.SDK_INT >= 30) alias ?: name else name } catch (_: SecurityException) { null }
        return AudioOutput(address, OutputKind.BLUETOOTH, name)
    }

    private val PHONE = AudioOutput("phone", OutputKind.PHONE)
    private val SPEAKER = AudioOutput("speaker", OutputKind.SPEAKER)
}

/** The outputs there are now. Looks twice a second: Telecom reports changes only to upstream's
 *  own classes, and this way they need no hook. */
@Composable
internal fun audioOutputs(ctx: Context, call: Call?): State<AudioOutputs> =
    produceState(AudioRouter.outputs(ctx, call), call) {
        while (true) {
            val now = AudioRouter.outputs(ctx, call)
            AudioRouter.keep(ctx, call, now)
            value = now
            delay(500)
        }
    }

@Composable
internal fun AudioOutput.label(): String = name ?: stringResource(kind.label)

/** What the audio button does: with just phone and speaker it switches between them, with more
 *  it opens the list. */
internal fun audioClick(ctx: Context, call: Call?, outputs: AudioOutputs, openList: () -> Unit) {
    if (outputs.all.size > 2) { openList(); return }
    val other = outputs.all.find { it.id != outputs.current?.id }
    if (outputs.all.size == 2 && other != null) AudioRouter.select(ctx, call, other)
    else BaresipService.instance?.toggleSpeakerphone()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioOutputSheet(ctx: Context, call: Call?, outputs: AudioOutputs, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).selectableGroup()
            .navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(R.string.m3_audio_output),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() }
            )
            outputs.all.forEach { output ->
                val selected = output.id == outputs.current?.id
                ListItem(
                    modifier = Modifier.selectable(selected = selected, role = Role.RadioButton) {
                        AudioRouter.select(ctx, call, output)
                        onDismiss()
                    }.padding(horizontal = 8.dp),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(output.kind.icon, null) },
                    headlineContent = { Text(output.label()) },
                    supportingContent = output.name?.let { { Text(stringResource(output.kind.label)) } },
                    trailingContent = { RadioButton(selected = selected, onClick = null) }
                )
            }
        }
    }
}

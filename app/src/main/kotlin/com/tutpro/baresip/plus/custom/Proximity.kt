package com.tutpro.baresip.plus.custom

// baresip+ M3: proximity sensing (screen off at the ear) that pauses on speakerphone and
// during video, when the phone isn't held to the ear.

import android.annotation.SuppressLint
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.util.Log
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.TAG

internal object Proximity {

    private const val CHECK_MS = 1000L

    // Not the main thread: asking for video waits for baresip's lock, which baresip can hold for
    // long while it draws video. Everything here runs on this thread.
    private val handler = Handler(HandlerThread("proximity").apply { start() }.looper)
    private var wakeLock: PowerManager.WakeLock? = null  // set while sensing is wanted

    // Speaker and video change in many places of the service and the UI. Looking once a second
    // during a call needs no hook in any of them, so upstream can change them freely.
    private val check = object : Runnable {
        override fun run() {
            val lock = wakeLock ?: return
            if (!BaresipService.isServiceRunning) {
                hold(lock, false)
                wakeLock = null
                return
            }
            hold(lock, !BaresipService.speakerPhone && !videoInCall())
            handler.postDelayed(this, CHECK_MS)
        }
    }

    /** Stands in for the body of BaresipService.proximitySensing(): [enable] is true from the
     *  start of a call (when the setting is on) and false after the last one. */
    fun handles(enable: Boolean, lock: PowerManager.WakeLock): Boolean {
        handler.post {
            handler.removeCallbacks(check)
            wakeLock = if (enable) lock else null
            if (enable) check.run() else hold(lock, false)
        }
        return true
    }

    private fun videoInCall(): Boolean {
        val calls = synchronized(BaresipService.calls) { BaresipService.calls.toList() }
        return calls.any {
            !it.onhold && !it.held &&
                if (it.status.value == "connected") it.videoEnabled() else it.videoCall
        }
    }

    @SuppressLint("WakelockTimeout", "Wakelock")
    private fun hold(lock: PowerManager.WakeLock, on: Boolean) {
        if (on == lock.isHeld) return
        try {
            if (on) lock.acquire() else lock.release()
        } catch (_: RuntimeException) {  // the ending service released it at the same moment
            return
        }
        Log.d(TAG, "Proximity sensing ${if (on) "on" else "off"}")
    }
}

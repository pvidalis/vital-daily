package com.vitalblue.vitaldaily.ui.journal

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.PowerManager
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/** Owns a single in-memory gate for the current activity. */
internal class JournalAccessGate(private val activity: ComponentActivity) {
    private val keyguard = activity.getSystemService(KeyguardManager::class.java)
    private val power = activity.getSystemService(PowerManager::class.java)
    private val session = JournalLockSession()
    private var started = false
    private var autoPrompt = true
    private var currentRequest: CancellationSignal? = null

    var canShowJournal by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) invalidate()
        }
    }

    fun register() {
        ContextCompat.registerReceiver(
            activity, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    fun onStart() {
        started = true
        val wasUnlocked = session.unlocked
        session.onStart(SystemClock.elapsedRealtime(), keyguard.isDeviceLocked || !power.isInteractive)
        if (wasUnlocked && !session.unlocked) invalidate()
        publish()
    }

    fun onResume() {
        if (keyguard.isDeviceLocked || !power.isInteractive) {
            invalidate()
        } else if (autoPrompt && !session.unlocked) {
            requestAuthentication()
        }
    }

    fun onStop() {
        started = false
        session.onStop(SystemClock.elapsedRealtime())
        publish()
    }

    fun close() {
        started = false
        invalidate()
        activity.unregisterReceiver(screenOff)
    }

    fun requestAuthentication() {
        if (!started || session.unlocked || currentRequest != null || !power.isInteractive) return
        autoPrompt = false
        if (!keyguard.isDeviceSecure) {
            message = "Ρύθμισε πρώτα PIN, μοτίβο ή κωδικό στις ρυθμίσεις του κινητού."
            return
        }

        message = null
        val request = CancellationSignal()
        currentRequest = request
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (currentRequest !== request) return
                currentRequest = null
                if (!power.isInteractive || keyguard.isDeviceLocked) {
                    invalidate()
                    return
                }
                session.unlock(SystemClock.elapsedRealtime())
                publish()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (currentRequest !== request) return
                currentRequest = null
                message = "Η επαλήθευση δεν ολοκληρώθηκε. Μπορείς να δοκιμάσεις ξανά."
            }
        }
        BiometricPrompt.Builder(activity)
            .setTitle("Ξεκλείδωμα VitalDaily")
            .setSubtitle("Χρησιμοποίησε το κλείδωμα του κινητού σου")
            .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
            .build()
            .authenticate(request, activity.mainExecutor, callback)
    }

    private fun invalidate() {
        session.lock()
        autoPrompt = true
        message = null
        val previous = currentRequest
        currentRequest = null
        previous?.cancel()
        publish()
    }

    private fun publish() {
        canShowJournal = started && session.unlocked
    }
}

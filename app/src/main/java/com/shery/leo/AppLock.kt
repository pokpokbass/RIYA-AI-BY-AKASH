package com.shery.leo

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * RIYA's own lock. It needs no special permission and no accessibility: it simply covers RIYA
 * until the owner proves it is them with the phone's fingerprint, face or PIN, or with RIYA's own
 * face check. Everything works offline.
 */
object AppLock {
    var locked by mutableStateOf(false)

    private var leftAt = 0L
    private var wentToBackground = false

    /** Can the phone's own lock (fingerprint, face or PIN) be used at all? */
    fun systemAvailable(context: Context): Boolean {
        val bm = BiometricManager.from(context)
        return if (Build.VERSION.SDK_INT >= 30) {
            bm.canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            kg?.isDeviceSecure == true || bm.canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        }
    }

    /** True when at least one way to unlock exists, so turning the lock on cannot lock the owner out. */
    fun usable(context: Context, prefs: Prefs): Boolean =
        systemAvailable(context) || (prefs.lockMethod == "face" && FaceStore.isEnrolled())

    fun coldStart(context: Context, prefs: Prefs) {
        locked = prefs.appLock && usable(context, prefs)
    }

    fun onStop() {
        leftAt = SystemClock.elapsedRealtime()
        wentToBackground = true
    }

    fun onStart(context: Context, prefs: Prefs) {
        if (prefs.appLock && wentToBackground && !locked && usable(context, prefs)) {
            val away = (SystemClock.elapsedRealtime() - leftAt) / 1000
            if (away >= prefs.lockTimeout) locked = true
        }
        wentToBackground = false
    }

    fun unlock() {
        locked = false
    }

    /** Shows the phone's own unlock screen. [onResult] gets true when the owner got through. */
    fun prompt(activity: FragmentActivity, title: String, onResult: (Boolean) -> Unit) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onResult(true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onResult(false)
            }
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("Use your fingerprint, face or phone PIN")
        if (Build.VERSION.SDK_INT >= 30) {
            info.setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION")
            info.setDeviceCredentialAllowed(true)
        }
        try {
            prompt.authenticate(info.build())
        } catch (_: Exception) {
            onResult(false)
        }
    }
}

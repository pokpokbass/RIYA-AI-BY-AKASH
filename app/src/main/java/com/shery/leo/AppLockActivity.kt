package com.shery.leo

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity

/** The lock screen that RIYA puts on top of another app. Wrong or cancelled: back to the home screen. */
class AppLockActivity : FragmentActivity() {
    private var target = ""
    private var cameraOk by mutableStateOf(false)
    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { cameraOk = it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LeoRuntime.init(this)
        val prefs = LeoRuntime.prefs
        I18n.use(this, prefs.appLang)
        target = intent.getStringExtra(EXTRA_PKG).orEmpty()
        cameraOk = cameraGranted(this)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        // The lock screen must not end up in screenshots or the recent-apps picture.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (I18n.isRtl()) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                LeoTheme {
                    LockScreen(
                        prefs = prefs,
                        hasCamera = cameraOk,
                        onRequestCamera = { askCamera.launch(Manifest.permission.CAMERA) },
                        onUnlocked = {
                            AppGuard.unlocked(target)
                            finish()
                        },
                        onIntruder = if (prefs.lockAlert) ({ photo: android.graphics.Bitmap? ->
                            GuardEngine.warn(this@AppLockActivity)
                            GuardEngine.alert(this@AppLockActivity, photo)
                        }) else null,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        target = intent.getStringExtra(EXTRA_PKG).orEmpty()
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        const val EXTRA_PKG = "pkg"
    }
}

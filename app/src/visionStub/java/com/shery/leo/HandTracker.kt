package com.shery.leo

import android.content.Context
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner

/** Used when the app is built without Vision (Lite edition, or `-Pvision=false`): it does nothing. */
@Suppress("UNUSED_PARAMETER")
class HandTracker(
    context: Context,
    sensitivity: () -> Float,
    onState: (HandState) -> Unit,
    onSwipe: (Swipe) -> Unit,
) {
    fun start(owner: LifecycleOwner, preview: PreviewView?) {}

    fun stop() {}

    companion object {
        const val supported = false

        fun selfTest(context: Context): String? = "Hand tracking is not part of this build."
    }
}

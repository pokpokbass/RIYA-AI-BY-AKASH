package com.shery.leo

/** What the hand tracker sees. Positions are 0..1 across the picture, as in a mirror. */
data class HandState(
    val present: Boolean = false,
    /** 0 = closed fist, 1 = fully open hand. */
    val openness: Float = 0f,
    val palmX: Float = 0.5f,
    val palmY: Float = 0.5f,
    /** 0 = thumb and index finger apart, 1 = touching. */
    val pinch: Float = 0f,
)

enum class Swipe { UP, DOWN }

/** The latest hand state, shared by the tracker (wherever it runs) and the Vision screen. */
object VisionHub {
    @Volatile var state = HandState()

    /** Why hand tracking is not working, in plain words; null when nothing is wrong. */
    @Volatile var error: String? = null

    /** Pictures the tracker has looked at since it started (0 means the camera gives it nothing). */
    @Volatile var frames = 0

    @Volatile var cameraOn = false

    fun reset() {
        state = HandState()
        error = null
        frames = 0
        cameraOn = false
    }
}

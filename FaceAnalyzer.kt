package com.shery.leo

import android.content.Context
import android.graphics.PointF
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A basic, fully offline "is this the owner?" check. The phone's face detector finds the outline of
 * the eyes, brows, nose, lips and jaw; RIYA turns that outline into a number list and compares it
 * with the owner's saved lists. It is good for catching a different person, but it is NOT as strong
 * as the phone's own fingerprint or face unlock, and a photo can fool it.
 */
object FaceAnalyzer {
    fun newDetector(): FaceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setMinFaceSize(0.2f)
            .build(),
    )

    private val TYPES = intArrayOf(
        FaceContour.FACE,
        FaceContour.LEFT_EYEBROW_TOP, FaceContour.LEFT_EYEBROW_BOTTOM,
        FaceContour.RIGHT_EYEBROW_TOP, FaceContour.RIGHT_EYEBROW_BOTTOM,
        FaceContour.LEFT_EYE, FaceContour.RIGHT_EYE,
        FaceContour.UPPER_LIP_TOP, FaceContour.UPPER_LIP_BOTTOM,
        FaceContour.LOWER_LIP_TOP, FaceContour.LOWER_LIP_BOTTOM,
        FaceContour.NOSE_BRIDGE, FaceContour.NOSE_BOTTOM,
    )

    /** The biggest (nearest) face in the picture. */
    fun biggest(faces: List<Face>): Face? = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }

    /** The face outline as numbers, turned upright and scaled by the distance between the eyes. */
    fun descriptor(face: Face): FloatArray? {
        val all = ArrayList<PointF>()
        for (t in TYPES) {
            val pts = face.getContour(t)?.points ?: return null
            if (pts.isEmpty()) return null
            all.addAll(pts)
        }
        val left = face.getContour(FaceContour.LEFT_EYE)?.points ?: return null
        val right = face.getContour(FaceContour.RIGHT_EYE)?.points ?: return null
        val lx = left.map { it.x }.average().toFloat()
        val ly = left.map { it.y }.average().toFloat()
        val rx = right.map { it.x }.average().toFloat()
        val ry = right.map { it.y }.average().toFloat()
        val dx = rx - lx
        val dy = ry - ly
        val iod = sqrt(dx * dx + dy * dy)
        if (iod < 8f) return null
        val angle = atan2(dy, dx)
        val ca = cos(-angle)
        val sa = sin(-angle)
        val ox = (lx + rx) / 2f
        val oy = (ly + ry) / 2f
        val out = FloatArray(all.size * 2)
        for (i in all.indices) {
            val x = (all[i].x - ox) / iod
            val y = (all[i].y - oy) / iod
            out[2 * i] = x * ca - y * sa
            out[2 * i + 1] = x * sa + y * ca
        }
        return out
    }

    /** Average distance between matching points of two outlines. Small = similar. */
    fun distance(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return Float.MAX_VALUE
        var sum = 0f
        var n = 0
        var i = 0
        while (i + 1 < a.size) {
            val dx = a[i] - b[i]
            val dy = a[i + 1] - b[i + 1]
            sum += sqrt(dx * dx + dy * dy)
            n++
            i += 2
        }
        return sum / n
    }
}

/** The owner's saved face outlines, locked with the phone's secure key. */
object FaceStore {
    private var samples: List<FloatArray> = emptyList()
    private var base = 0.06f
    private var file: File? = null
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        file = File(context.applicationContext.filesDir, "owner_face.dat")
        try {
            val o = JSONObject(SecureStore.decryptString(file!!.readText()))
            base = o.optDouble("base", 0.06).toFloat()
            val arr = o.getJSONArray("samples")
            val list = ArrayList<FloatArray>()
            for (i in 0 until arr.length()) {
                val a = arr.getJSONArray(i)
                list.add(FloatArray(a.length()) { a.getDouble(it).toFloat() })
            }
            samples = list
        } catch (_: Exception) {
            samples = emptyList()
        }
    }

    fun isEnrolled(): Boolean = samples.size >= 3

    fun clear() {
        samples = emptyList()
        try { file?.delete() } catch (_: Exception) {}
    }

    fun save(newSamples: List<FloatArray>) {
        samples = newSamples
        // How far apart the owner's own pictures are: the yardstick for "is this someone else?".
        val nearest = newSamples.indices.map { i ->
            newSamples.indices.filter { it != i }.minOfOrNull { j -> FaceAnalyzer.distance(newSamples[i], newSamples[j]) } ?: 0f
        }.sorted()
        base = if (nearest.isEmpty()) 0.06f else nearest[nearest.size / 2]
        try {
            val arr = JSONArray()
            for (s in newSamples) {
                val a = JSONArray()
                for (v in s) a.put(v.toDouble())
                arr.put(a)
            }
            file?.writeText(SecureStore.encryptString(JSONObject().put("base", base.toDouble()).put("samples", arr).toString()))
        } catch (_: Exception) {
        }
    }

    fun minDistance(d: FloatArray): Float = samples.minOfOrNull { FaceAnalyzer.distance(it, d) } ?: Float.MAX_VALUE

    /** Sensitivity 1 (lenient) to 5 (strict). */
    fun threshold(sensitivity: Int): Float {
        val mult = floatArrayOf(2.6f, 2.1f, 1.7f, 1.4f, 1.2f)[(sensitivity - 1).coerceIn(0, 4)]
        return base.coerceAtLeast(0.04f) * mult
    }

    /** At most 1 means "this is the owner". */
    fun ratio(d: FloatArray, sensitivity: Int): Float = minDistance(d) / threshold(sensitivity)
}

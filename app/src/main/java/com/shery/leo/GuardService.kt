package com.shery.leo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetector
import java.util.concurrent.Executors

/**
 * Guard mode. Switched on by the owner, it sleeps until the phone is picked up or the screen turns
 * on, then looks through the front camera for about half a minute. If the face it sees is not the
 * owner's, it warns out loud, waits a few seconds for the owner to come back, and then takes a
 * picture and sends the alert. Nothing is watched while it sleeps.
 */
class GuardService : LifecycleService() {
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var detector: FaceDetector? = null
    private var provider: ProcessCameraProvider? = null
    private lateinit var prefs: Prefs

    private var scanning = false
    private var scanEndsAt = 0L
    private var graceUntil = 0L
    private var lastAlertAt = 0L
    private var lastAnalyzed = 0L
    private var badCount = 0

    private var sensors: SensorManager? = null
    private var motionSensor: Sensor? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            scan(30_000)
        }
    }

    private val motion = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent?) {
            scan(25_000)
            armMotion()
        }
    }

    private val watchdog = object : Runnable {
        override fun run() {
            if (!scanning) return
            val now = SystemClock.elapsedRealtime()
            if (graceUntil != 0L && now > graceUntil + 4000) graceUntil = 0L
            if (now >= scanEndsAt && graceUntil == 0L) stopScan() else main.postDelayed(this, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        LeoRuntime.init(this)
        prefs = LeoRuntime.prefs
        if (!startAsForeground()) {
            // No camera permission (or Android refused): never crash, just do not start.
            stopSelf()
            return
        }
        running = true
        detector = FaceAnalyzer.newDetector()
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        armMotion()
        scan(20_000)
    }

    private fun startAsForeground(): Boolean {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("sigma_guard", "RIYA Guard", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(this, "sigma_guard")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("RIYA Guard is on")
            .setContentText("Watching for anyone else using this phone.")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        return try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(1002, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
            } else {
                startForeground(1002, n)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun armMotion() {
        try {
            val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            sensors = sm
            motionSensor = sm.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)
            motionSensor?.let { sm.requestTriggerSensor(motion, it) }
        } catch (_: Exception) {
        }
    }

    /** Look through the camera for [durationMs] (or longer if already looking). */
    private fun scan(durationMs: Long) {
        scanEndsAt = maxOf(scanEndsAt, SystemClock.elapsedRealtime() + durationMs)
        if (scanning) return
        scanning = true
        badCount = 0
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy -> analyze(proxy) }
                p.unbindAll()
                p.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                main.postDelayed(watchdog, 1000)
            } catch (_: Exception) {
                scanning = false
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun stopScan() {
        scanning = false
        try {
            provider?.unbindAll()
        } catch (_: Exception) {
        }
    }

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    private fun analyze(proxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val media = proxy.image
        val det = detector
        if (media == null || det == null || now - lastAnalyzed < 700) {
            proxy.close()
            return
        }
        lastAnalyzed = now
        val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        det.process(input)
            .addOnSuccessListener { faces -> onFaces(faces, proxy) }
            .addOnCompleteListener { proxy.close() }
    }

    private fun onFaces(faces: List<Face>, proxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val face = FaceAnalyzer.biggest(faces)
        if (face == null) {
            badCount = 0
            return
        }
        val d = FaceAnalyzer.descriptor(face) ?: return
        if (FaceStore.ratio(d, prefs.guardSensitivity) <= 1f) {
            // It is the owner: stand down, and stop looking soon.
            badCount = 0
            if (graceUntil != 0L) {
                graceUntil = 0L
                GuardEngine.ownerBack()
            }
            scanEndsAt = minOf(scanEndsAt, now + 4000)
            return
        }
        badCount += 1
        if (badCount < 3) return
        if (graceUntil == 0L) {
            if (now - lastAlertAt > 120_000) {
                graceUntil = now + 9000
                scanEndsAt = maxOf(scanEndsAt, graceUntil + 3000)
                GuardEngine.warn(this)
            }
        } else if (now >= graceUntil) {
            val photo = upright(proxy)
            graceUntil = 0L
            lastAlertAt = now
            badCount = 0
            GuardEngine.alert(this, photo)
        }
    }

    private fun upright(proxy: ImageProxy): Bitmap? = try {
        val bmp = proxy.toBitmap()
        val deg = proxy.imageInfo.rotationDegrees
        if (deg == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
    } catch (_: Exception) {
        null
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacksAndMessages(null)
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        try { motionSensor?.let { sensors?.cancelTriggerSensor(motion, it) } } catch (_: Exception) {}
        try { provider?.unbindAll() } catch (_: Exception) {}
        detector?.close()
        executor.shutdown()
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, GuardService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GuardService::class.java))
        }
    }
}

package com.quizai.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps one user-approved MediaProjection session alive and emits a JPEG only
 * when the sampled screen content changes materially.
 */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private val stopped = AtomicBoolean(false)
    private var lastSample: ByteArray? = null
    private var lastEmitAt = 0L
    private var lastInspectAt = 0L
    private var frameBusy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSession()
            return START_NOT_STICKY
        }
        if (projection != null) return START_STICKY

        createChannel()
        val stopIntent = PendingIntent.getService(
            this, 4104, Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("QuizAI — پایش خودکار فعال است")
            .setContentText("با تغییر سؤال، پاسخ جدید بررسی می‌شود.")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "توقف پایش", stopIntent).build())
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            sendFailure("مجوز ضبط صفحه معتبر نیست. دوباره اجازه ضبط را صادر کن.")
            stopSession()
            return START_NOT_STICKY
        }

        startContinuousCapture(resultCode, data)
        return START_STICKY
    }

    private fun startContinuousCapture(resultCode: Int, data: Intent) {
        try {
            stopped.set(false)
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val activeProjection = manager.getMediaProjection(resultCode, data)
                ?: error("سیستم ضبط صفحه را فعال نکرد.")
            projection = activeProjection

            worker = HandlerThread("quizai-continuous-capture").also { it.start() }
            handler = Handler(worker!!.looper)
            projectionCallback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (!stopped.get()) {
                        sendFailure("اشتراک‌گذاری صفحه توسط سیستم متوقف شد.")
                        stopSession(stopProjection = false)
                    }
                }
            }
            activeProjection.registerCallback(projectionCallback!!, handler)

            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            imageReader!!.setOnImageAvailableListener({ reader ->
                val image = try { reader.acquireLatestImage() } catch (_: Exception) { null } ?: return@setOnImageAvailableListener
                try {
                    inspectFrame(image, width, height)
                } catch (error: Exception) {
                    sendFailure(error.message ?: "بررسی تغییر صفحه ناموفق بود.")
                } finally {
                    image.close()
                }
            }, handler)

            virtualDisplay = activeProjection.createVirtualDisplay(
                "QuizAI-ContinuousCapture", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader!!.surface, null, handler
            ) ?: error("سیستم نتوانست تصویر صفحه را آماده کند.")
            sendStatus("پایش خودکار صفحه فعال شد؛ منتظر سؤال جدید هستم.")
        } catch (error: Exception) {
            sendFailure(error.message ?: "شروع پایش مداوم صفحه ناموفق بود.")
            stopSession()
        }
    }

    private fun inspectFrame(image: Image, width: Int, height: Int) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (frameBusy || now - lastInspectAt < INSPECT_INTERVAL_MS) return
        lastInspectAt = now

        val plane = image.planes[0]
        val buffer = plane.buffer
        val sample = sampleFrame(buffer, plane.rowStride, plane.pixelStride, width, height)
        val previous = lastSample
        lastSample = sample
        val changed = previous == null || differenceRatio(previous, sample) >= CHANGE_THRESHOLD
        if (!changed || now - lastEmitAt < EMIT_COOLDOWN_MS) return

        frameBusy = true
        lastEmitAt = now
        try {
            val padded = Bitmap.createBitmap(
                width + (plane.rowStride - plane.pixelStride * width) / plane.pixelStride,
                height, Bitmap.Config.ARGB_8888
            )
            padded.copyPixelsFromBuffer(plane.buffer.apply { rewind() })
            val bitmap = Bitmap.createBitmap(padded, 0, 0, width, height)
            padded.recycle()
            val file = File(cacheDir, "quizai-capture-${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)) { "ذخیره تصویر صفحه ناموفق بود." }
            }
            bitmap.recycle()
            sendBroadcast(
                Intent(ACTION_CAPTURE_READY).setPackage(packageName)
                    .putExtra(EXTRA_FILE_PATH, file.absolutePath)
            )
        } catch (error: Exception) {
            sendFailure(error.message ?: "ثبت تصویر جدید ناموفق بود.")
        } finally {
            frameBusy = false
        }
    }

    private fun sampleFrame(buffer: ByteBuffer, rowStride: Int, pixelStride: Int, width: Int, height: Int): ByteArray {
        val result = ByteArray(SAMPLE_SIDE * SAMPLE_SIDE)
        val view = buffer.duplicate()
        var index = 0
        for (sy in 0 until SAMPLE_SIDE) {
            val y = (sy * (height - 1) / (SAMPLE_SIDE - 1)).coerceAtLeast(0)
            for (sx in 0 until SAMPLE_SIDE) {
                val x = (sx * (width - 1) / (SAMPLE_SIDE - 1)).coerceAtLeast(0)
                val offset = y * rowStride + x * pixelStride
                val r = view.get(offset).toInt() and 0xff
                val g = view.get(offset + 1).toInt() and 0xff
                val b = view.get(offset + 2).toInt() and 0xff
                result[index++] = ((r * 3 + g * 6 + b) / 10).toByte()
            }
        }
        return result
    }

    private fun differenceRatio(old: ByteArray, new: ByteArray): Float {
        var changed = 0
        for (i in old.indices) {
            val a = old[i].toInt() and 0xff
            val b = new[i].toInt() and 0xff
            if (kotlin.math.abs(a - b) >= PIXEL_DELTA) changed++
        }
        return changed.toFloat() / old.size
    }

    private fun sendStatus(message: String) {
        sendBroadcast(Intent(ACTION_CAPTURE_STATUS).setPackage(packageName).putExtra(EXTRA_ERROR_MESSAGE, message))
    }

    private fun sendFailure(message: String) {
        sendBroadcast(Intent(ACTION_CAPTURE_FAILED).setPackage(packageName).putExtra(EXTRA_ERROR_MESSAGE, message))
    }

    private fun stopSession(stopProjection: Boolean = true) {
        if (!stopped.compareAndSet(false, true)) return
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.setOnImageAvailableListener(null, null); imageReader?.close() }
        imageReader = null
        val active = projection
        projection = null
        runCatching { projectionCallback?.let { active?.unregisterCallback(it) } }
        projectionCallback = null
        if (stopProjection) runCatching { active?.stop() }
        handler?.removeCallbacksAndMessages(null)
        worker?.quitSafely()
        worker = null
        handler = null
        lastSample = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        sendBroadcast(Intent(ACTION_CAPTURE_STOPPED).setPackage(packageName))
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "QuizAI automatic screen monitoring", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopSession()
        super.onDestroy()
    }

    companion object {
        const val ACTION_CAPTURE_READY = "com.quizai.capture.READY"
        const val ACTION_CAPTURE_FAILED = "com.quizai.capture.FAILED"
        const val ACTION_CAPTURE_STATUS = "com.quizai.capture.STATUS"
        const val ACTION_CAPTURE_STOPPED = "com.quizai.capture.STOPPED"
        const val ACTION_STOP = "com.quizai.capture.STOP"
        const val EXTRA_FILE_PATH = "filePath"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_RESULT_DATA = "resultData"
        const val EXTRA_ERROR_MESSAGE = "message"
        private const val CHANNEL_ID = "quizai_capture"
        private const val NOTIFICATION_ID = 4102
        private const val SAMPLE_SIDE = 36
        private const val INSPECT_INTERVAL_MS = 850L
        private const val EMIT_COOLDOWN_MS = 1700L
        private const val CHANGE_THRESHOLD = 0.075f
        private const val PIXEL_DELTA = 24
    }
}

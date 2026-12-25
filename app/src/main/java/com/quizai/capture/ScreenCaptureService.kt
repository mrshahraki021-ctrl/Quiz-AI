package com.quizai.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captures exactly one frame after explicit MediaProjection consent.
 * A fresh consent token is required for every capture session.
 */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private val finished = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("QuizAI")
            .setContentText("در حال دریافت یک تصویر با اجازه شما")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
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
            finishCapture()
            return START_NOT_STICKY
        }

        startSingleCapture(resultCode, data)
        return START_NOT_STICKY
    }

    private fun startSingleCapture(resultCode: Int, data: Intent) {
        try {
            finished.set(false)
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val activeProjection = manager.getMediaProjection(resultCode, data)
                ?: error("سیستم ضبط صفحه را فعال نکرد.")
            projection = activeProjection

            worker = HandlerThread("quizai-capture").also { it.start() }
            val handler = Handler(worker!!.looper)

            projectionCallback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (!finished.get()) {
                        sendFailure("اشتراک‌گذاری صفحه توسط سیستم متوقف شد. دوباره تلاش کن.")
                        finishCapture(stopProjection = false)
                    }
                }
            }
            // Android 14+ requires a callback before createVirtualDisplay().
            activeProjection.registerCallback(projectionCallback!!, handler)

            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
            val density = metrics.densityDpi

            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            imageReader!!.setOnImageAvailableListener({ reader ->
                if (finished.get()) return@setOnImageAvailableListener
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val plane = image.planes[0]
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width
                    val padded = Bitmap.createBitmap(
                        width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888
                    )
                    padded.copyPixelsFromBuffer(plane.buffer)
                    val bitmap = Bitmap.createBitmap(padded, 0, 0, width, height)
                    padded.recycle()

                    val file = File(cacheDir, "quizai-capture-${System.currentTimeMillis()}.jpg")
                    FileOutputStream(file).use { output ->
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
                            "ذخیره تصویر صفحه ناموفق بود."
                        }
                    }
                    bitmap.recycle()
                    sendBroadcast(
                        Intent(ACTION_CAPTURE_READY)
                            .setPackage(packageName)
                            .putExtra(EXTRA_FILE_PATH, file.absolutePath)
                    )
                    finishCapture()
                } catch (error: Exception) {
                    sendFailure(error.message ?: "ذخیره تصویر صفحه ناموفق بود.")
                    finishCapture()
                } finally {
                    image.close()
                }
            }, handler)

            virtualDisplay = activeProjection.createVirtualDisplay(
                "QuizAI-SingleCapture",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader!!.surface,
                null,
                handler
            ) ?: error("سیستم نتوانست تصویر صفحه را آماده کند.")
        } catch (error: Exception) {
            sendFailure(error.message ?: "شروع دریافت تصویر ناموفق بود.")
            finishCapture()
        }
    }

    private fun sendFailure(message: String) {
        sendBroadcast(
            Intent(ACTION_CAPTURE_FAILED)
                .setPackage(packageName)
                .putExtra(EXTRA_ERROR_MESSAGE, message)
        )
    }

    private fun finishCapture(stopProjection: Boolean = true) {
        if (!finished.compareAndSet(false, true)) return
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.setOnImageAvailableListener(null, null); imageReader?.close() }
        imageReader = null
        val activeProjection = projection
        projection = null
        runCatching { projectionCallback?.let { activeProjection?.unregisterCallback(it) } }
        projectionCallback = null
        if (stopProjection) runCatching { activeProjection?.stop() }
        worker?.quitSafely()
        worker = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "QuizAI screen capture", NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        finishCapture()
        super.onDestroy()
    }

    companion object {
        const val ACTION_CAPTURE_READY = "com.quizai.capture.READY"
        const val ACTION_CAPTURE_FAILED = "com.quizai.capture.FAILED"
        const val EXTRA_FILE_PATH = "filePath"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_RESULT_DATA = "resultData"
        const val EXTRA_ERROR_MESSAGE = "message"
        private const val CHANNEL_ID = "quizai_capture"
        private const val NOTIFICATION_ID = 4102
    }
}

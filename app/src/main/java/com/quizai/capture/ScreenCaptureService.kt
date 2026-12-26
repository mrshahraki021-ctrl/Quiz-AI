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
import java.util.concurrent.atomic.AtomicBoolean

/** Keeps the user-approved screen projection ready; a frame is captured only after the floating button is tapped. */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private val stopped = AtomicBoolean(false)
    private val pendingRequest = java.util.concurrent.atomic.AtomicLong(0L)
    private var frameBusy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSession()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_CAPTURE_COMPLETE) {
            pendingRequest.compareAndSet(intent.getLongExtra(EXTRA_REQUEST_ID, 0L), 0L)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_CAPTURE_NOW) {
            if (projection == null) {
                sendFailure("ضبط صفحه فعال نیست؛ ابتدا دستیار را از داخل QuizAI شروع کن.")
            } else {
                pendingRequest.set(intent.getLongExtra(EXTRA_REQUEST_ID, 0L))
                // Re-attaching the surface forces a fresh frame even on a static screen.
                runCatching { virtualDisplay?.setSurface(null); virtualDisplay?.setSurface(imageReader?.surface) }
            }
            return START_NOT_STICKY
        }
        if (projection != null) return START_NOT_STICKY

        createChannel()
        val stopIntent = PendingIntent.getService(
            this, 4104, Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("QuizAI — دستیار آماده است")
            .setContentText("متن سؤال روی دستگاه تشخیص داده می‌شود.")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "توقف", stopIntent).build())
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTIFICATION_ID, notification)

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            sendFailure("مجوز ضبط صفحه معتبر نیست. دوباره اجازه ضبط را صادر کن.")
            stopSession()
            return START_NOT_STICKY
        }
        startContinuousCapture(resultCode, data)
        return START_NOT_STICKY
    }

    private fun startContinuousCapture(resultCode: Int, data: Intent) {
        try {
            stopped.set(false)
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val activeProjection = manager.getMediaProjection(resultCode, data) ?: error("سیستم ضبط صفحه را فعال نکرد.")
            projection = activeProjection
            worker = HandlerThread("quizai-fast-capture").also { it.start() }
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
                try { inspectFrame(image, width, height) }
                catch (error: Exception) { sendFailure(error.message ?: "بررسی تغییر صفحه ناموفق بود.") }
                finally { image.close() }
            }, handler)
            virtualDisplay = activeProjection.createVirtualDisplay(
                "QuizAI-FastCapture", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader!!.surface, null, handler
            ) ?: error("سیستم نتوانست تصویر صفحه را آماده کند.")
            sendStatus("ضبط صفحه آماده است؛ برای تحلیل هر سؤال دکمه شناور را بزن.")
        } catch (error: Exception) {
            sendFailure(error.message ?: "شروع پایش مداوم صفحه ناموفق بود.")
            stopSession()
        }
    }

    private fun inspectFrame(image: Image, width: Int, height: Int) {
        if (frameBusy) return
        val requestId = pendingRequest.getAndSet(0L)
        if (requestId == 0L) return
        frameBusy = true
        var padded: Bitmap? = null
        var cropped: Bitmap? = null
        var file: File? = null
        try {
            val plane = image.planes[0]
            val paddedWidth = width + (plane.rowStride - plane.pixelStride * width) / plane.pixelStride
            val source = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888).also { padded = it }
            source.copyPixelsFromBuffer(plane.buffer.duplicate().apply { position(0) })
            // May return `source` itself when there is no row padding.
            val output = Bitmap.createBitmap(source, 0, 0, width, height).also { cropped = it }
            val target = File(cacheDir, "quizai-frame-$requestId.jpg").also { file = it }
            FileOutputStream(target).use { stream ->
                check(output.compress(Bitmap.CompressFormat.JPEG, 95, stream)) { "ذخیره تصویر صفحه ناموفق بود." }
            }
            sendBroadcast(Intent(ACTION_CAPTURE_READY).setPackage(packageName)
                .putExtra(EXTRA_FILE_PATH, target.absolutePath).putExtra(EXTRA_REQUEST_ID, requestId))
        } catch (error: Exception) {
            file?.delete()
            sendFailure(error.message ?: "ثبت تصویر جدید ناموفق بود.")
        } finally {
            cropped?.recycle()
            if (padded !== cropped) padded?.recycle()
            frameBusy = false
        }
    }

    private fun sendStatus(message: String) {
        sendBroadcast(Intent(ACTION_CAPTURE_STATUS).setPackage(packageName).putExtra(EXTRA_ERROR_MESSAGE, message))
    }
    private fun sendFailure(message: String) {
        pendingRequest.set(0L)
        sendBroadcast(Intent(ACTION_CAPTURE_FAILED).setPackage(packageName).putExtra(EXTRA_ERROR_MESSAGE, message))
    }

    private fun stopSession(stopProjection: Boolean = true) {
        if (!stopped.compareAndSet(false, true)) return
        runCatching { virtualDisplay?.release() }; virtualDisplay = null
        runCatching { imageReader?.setOnImageAvailableListener(null, null); imageReader?.close() }; imageReader = null
        val active = projection; projection = null
        runCatching { projectionCallback?.let { active?.unregisterCallback(it) } }; projectionCallback = null
        if (stopProjection) runCatching { active?.stop() }
        handler?.removeCallbacksAndMessages(null); worker?.quitSafely()
        worker = null; handler = null; pendingRequest.set(0L)
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        sendBroadcast(Intent(ACTION_CAPTURE_STOPPED).setPackage(packageName))
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "QuizAI automatic screen monitoring", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }
    override fun onDestroy() { stopSession(); super.onDestroy() }

    companion object {
        const val ACTION_CAPTURE_READY = "com.quizai.capture.READY"
        const val ACTION_CAPTURE_FAILED = "com.quizai.capture.FAILED"
        const val ACTION_CAPTURE_STATUS = "com.quizai.capture.STATUS"
        const val ACTION_CAPTURE_STOPPED = "com.quizai.capture.STOPPED"
        const val ACTION_STOP = "com.quizai.capture.STOP"
        const val ACTION_CAPTURE_NOW = "com.quizai.capture.CAPTURE_NOW"
        const val ACTION_CAPTURE_COMPLETE = "com.quizai.capture.COMPLETE"
        const val EXTRA_REQUEST_ID = "requestId"
        const val EXTRA_FILE_PATH = "filePath"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_RESULT_DATA = "resultData"
        const val EXTRA_ERROR_MESSAGE = "message"
        private const val CHANNEL_ID = "quizai_capture"
        private const val NOTIFICATION_ID = 4102
    }
}

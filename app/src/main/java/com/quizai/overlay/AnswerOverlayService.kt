package com.quizai.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import androidx.core.content.ContextCompat
import com.quizai.capture.ScreenCaptureService
import android.widget.LinearLayout
import android.widget.TextView

class AnswerOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var overlayRoot: LinearLayout? = null
    private var answerView: TextView? = null
    private var captureButton: Button? = null
    private var highlightView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        createNotificationChannel()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("QuizAI فعال است")
            .setContentText("پنل پاسخ شناور آماده نمایش است.")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val text = intent?.getStringExtra(EXTRA_ANSWER) ?: "QuizAI آماده تحلیل است"
        if (answerView == null) showOverlay(text) else animateAnswer(text)
        // Wait until the capture service has received the completion signal before accepting another tap.
        captureButton?.postDelayed({
            captureButton?.isEnabled = true
            captureButton?.text = "تشخیص و پاسخ"
        }, 250L)
        showAnswerHighlight(
            intent?.getIntExtra(EXTRA_BOUNDS_LEFT, -1) ?: -1,
            intent?.getIntExtra(EXTRA_BOUNDS_TOP, -1) ?: -1,
            intent?.getIntExtra(EXTRA_BOUNDS_RIGHT, -1) ?: -1,
            intent?.getIntExtra(EXTRA_BOUNDS_BOTTOM, -1) ?: -1
        )
        return START_NOT_STICKY
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showOverlay(text: String) {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(14))
            background = GradientDrawable().apply {
                colors = intArrayOf(Color.argb(245, 12, 44, 40), Color.argb(248, 6, 11, 20))
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
                cornerRadius = dp(24).toFloat()
                setStroke(2, Color.argb(130, 61, 245, 160))
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            this.text = "⠿  QuizAI  •  پاسخ"
            setTextColor(Color.rgb(61, 245, 160))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        val close = Button(this).apply {
            this.text = "×"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                startService(Intent(this@AnswerOverlayService, ScreenCaptureService::class.java)
                    .setAction(ScreenCaptureService.ACTION_STOP))
                stopSelf()
            }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(header)

        answerView = TextView(this).apply {
            this.text = text
            setTextColor(Color.rgb(244, 247, 250))
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            textSize = 24f
            minHeight = dp(52)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(4, 16, 4, 8)
            maxLines = 3
        }
        root.addView(answerView)
        answerView?.alpha = 0f
        answerView?.translationY = 10f
        answerView?.animate()?.alpha(1f)?.translationY(0f)?.setDuration(260)?.start()

        captureButton = Button(this).apply {
            this.text = "تشخیص و پاسخ"
            textSize = 15f
            setTextColor(Color.rgb(8, 13, 20))
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                colors = intArrayOf(Color.rgb(61, 245, 160), Color.rgb(92, 225, 230))
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener {
                if (!isEnabled) return@setOnClickListener
                isEnabled = false
                this.text = "در حال بررسی سؤال…"
                removeHighlight()
                answerView?.text = "در حال گرفتن تصویر و تشخیص متن سؤال…"
                // Hide the panel so it never ends up inside the OCR frame.
                overlayRoot?.alpha = 0f
                postDelayed({
                    com.quizai.QuizPipeline.tap(this@AnswerOverlayService)
                }, 120L)
                postDelayed({ overlayRoot?.alpha = 1f }, 650L)
            }
        }
        root.addView(captureButton, LinearLayout.LayoutParams(-1, dp(48)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(6)
            leftMargin = 0
            rightMargin = 0
        })
        captureButton?.setAllCaps(false)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(36)
            val density = resources.displayMetrics.density
            width = minOf(
                resources.displayMetrics.widthPixels - (32 * density).toInt(),
                (340 * density).toInt()
            )
        }

        val dragListener = object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var downX = 0f
            private var downY = 0f
            override fun onTouch(view: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        downX = event.rawX
                        downY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val screenWidth = resources.displayMetrics.widthPixels
                        val screenHeight = resources.displayMetrics.heightPixels
                        val nextX = initialX + (event.rawX - downX).toInt()
                        val nextY = initialY + (event.rawY - downY).toInt()
                        val horizontalLimit = ((screenWidth - root.width) / 2).coerceAtLeast(0)
                        params.x = nextX.coerceIn(-horizontalLimit, horizontalLimit)
                        params.y = nextY.coerceIn(0, (screenHeight - root.height).coerceAtLeast(0))
                        runCatching { windowManager?.updateViewLayout(root, params) }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
                }
                return false
            }
        }
        header.setOnTouchListener(dragListener)
        title.setOnTouchListener(dragListener)

        windowManager?.addView(root, params)
        overlayRoot = root
    }

    private fun animateAnswer(text: String) {
        val view = answerView ?: return
        view.animate().cancel()
        view.animate().alpha(0f).translationY(6f).setDuration(110).withEndAction {
            view.text = text
            view.animate().alpha(1f).translationY(0f).setDuration(220).start()
        }.start()
    }

    private fun showAnswerHighlight(left: Int, top: Int, right: Int, bottom: Int) {
        removeHighlight()
        if (left !in 0..999 || top !in 0..999 || right !in 1..1000 || bottom !in 1..1000 ||
            right <= left || bottom <= top
        ) return

        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay?.getRealMetrics(metrics)
        val x = (metrics.widthPixels * left / 1000f).toInt()
        val y = (metrics.heightPixels * top / 1000f).toInt()
        val width = (metrics.widthPixels * (right - left) / 1000f).toInt().coerceAtLeast(24)
        val height = (metrics.heightPixels * (bottom - top) / 1000f).toInt().coerceAtLeast(24)
        val outline = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = 18f
                setStroke(dp(3), Color.rgb(61, 245, 160))
            }
        }
        val params = WindowManager.LayoutParams(
            width,
            height,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = x
            this.y = y
        }
        runCatching {
            windowManager?.addView(outline, params)
            highlightView = outline
            // Briefly confirm the selected option, then leave only the answer panel visible.
            Handler(Looper.getMainLooper()).postDelayed({
                if (highlightView === outline) removeHighlight()
            }, 2500L)
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE

    private fun removeHighlight() {
        highlightView?.let { runCatching { windowManager?.removeView(it) } }
        highlightView = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "QuizAI floating answer", NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        removeHighlight()
        overlayRoot?.let { runCatching { windowManager?.removeView(it) } }
        overlayRoot = null
        answerView = null
        captureButton = null
        windowManager = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ANSWER = "com.quizai.overlay.ANSWER"
        const val EXTRA_BOUNDS_LEFT = "com.quizai.overlay.BOUNDS_LEFT"
        const val EXTRA_BOUNDS_TOP = "com.quizai.overlay.BOUNDS_TOP"
        const val EXTRA_BOUNDS_RIGHT = "com.quizai.overlay.BOUNDS_RIGHT"
        const val EXTRA_BOUNDS_BOTTOM = "com.quizai.overlay.BOUNDS_BOTTOM"
        private const val CHANNEL_ID = "quizai_overlay"
        private const val NOTIFICATION_ID = 4103
    }
}

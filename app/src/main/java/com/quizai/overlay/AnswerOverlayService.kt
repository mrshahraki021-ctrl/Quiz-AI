package com.quizai.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class AnswerOverlayService : Service() {
    private var manager: WindowManager? = null
    private var answerView: TextView? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        val text = intent?.getStringExtra(EXTRA_ANSWER) ?: "QuizAI آماده تحلیل است"
        if (answerView != null) { answerView?.text = text; return START_NOT_STICKY }
        manager = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = TextView(this).apply {
            this.text = text; setTextColor(Color.WHITE); textSize = 14f
            typeface = Typeface.DEFAULT_BOLD; setPadding(28, 20, 28, 20)
            setBackgroundColor(Color.rgb(28, 35, 62))
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END; x = 20; y = 180
        }
        manager?.addView(view, params); answerView = view
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        answerView?.let { runCatching { manager?.removeView(it) } }
        answerView = null; manager = null; super.onDestroy()
    }
    companion object { const val EXTRA_ANSWER = "com.quizai.overlay.ANSWER" }
}

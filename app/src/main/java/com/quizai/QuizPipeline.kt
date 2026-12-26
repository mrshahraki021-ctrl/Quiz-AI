package com.quizai

import android.content.*
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.quizai.analysis.QuestionTextRecognizer
import com.quizai.analysis.QuizHistoryStore
import com.quizai.capture.ScreenCaptureService
import com.quizai.data.QuizAnalysisClient
import com.quizai.overlay.AnswerOverlayService
import kotlinx.coroutines.*

/** App-scoped: keeps answering while the game is in front, whatever screen or Activity exists. */
object QuizPipeline {
    var status by mutableStateOf("برای شروع، دستیار را فعال کن.")
    var busy by mutableStateOf(false)
    var monitoring by mutableStateOf(false)

    private var app: Context? = null
    private val gate = RequestGate()
    private var frame: CompletableDeferred<String>? = null
    private var requestId = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val recognizer by lazy { QuestionTextRecognizer() }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val message = intent.getStringExtra(ScreenCaptureService.EXTRA_ERROR_MESSAGE)
            when (intent.action) {
                ScreenCaptureService.ACTION_CAPTURE_READY ->
                    intent.getStringExtra(ScreenCaptureService.EXTRA_FILE_PATH)?.let { path ->
                        val id = intent.getLongExtra(ScreenCaptureService.EXTRA_REQUEST_ID, 0L)
                        // A frame for an expired request is deleted, never analysed.
                        if (id != requestId || frame?.complete(path) != true) java.io.File(path).delete()
                    }
                ScreenCaptureService.ACTION_CAPTURE_STATUS -> { monitoring = true; message?.let { status = it } }
                ScreenCaptureService.ACTION_CAPTURE_STOPPED -> { monitoring = false; status = "دستیار متوقف شد."; frame?.completeExceptionally(IllegalStateException(status)) }
                ScreenCaptureService.ACTION_CAPTURE_FAILED -> {
                    val text = message ?: "دریافت تصویر ناموفق بود."
                    if (frame?.completeExceptionally(IllegalStateException(text)) != true) show(text)
                }
            }
        }
    }

    fun init(context: Context) {
        if (app != null) return
        val c = context.applicationContext
        app = c
        val filter = IntentFilter().apply {
            addAction(ScreenCaptureService.ACTION_CAPTURE_READY)
            addAction(ScreenCaptureService.ACTION_CAPTURE_FAILED)
            addAction(ScreenCaptureService.ACTION_CAPTURE_STATUS)
            addAction(ScreenCaptureService.ACTION_CAPTURE_STOPPED)
        }
        ContextCompat.registerReceiver(c, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun show(text: String, b: com.quizai.domain.QuizOptionBounds? = null) {
        val c = app ?: return
        status = text
        if (!Settings.canDrawOverlays(c)) return
        val i = Intent(c, AnswerOverlayService::class.java)
            .putExtra(AnswerOverlayService.EXTRA_ANSWER, text)
            .putExtra(AnswerOverlayService.EXTRA_BOUNDS_LEFT, b?.left ?: -1)
            .putExtra(AnswerOverlayService.EXTRA_BOUNDS_TOP, b?.top ?: -1)
            .putExtra(AnswerOverlayService.EXTRA_BOUNDS_RIGHT, b?.right ?: -1)
            .putExtra(AnswerOverlayService.EXTRA_BOUNDS_BOTTOM, b?.bottom ?: -1)
        runCatching { ContextCompat.startForegroundService(c, i) }
    }

    /** Called by the floating button; the 9-second deadline starts here. */
    fun tap(context: Context) {
        init(context)
        val c = app ?: return
        scope.launch {
            var path: String? = null
            try {
                gate.run(cleanup = {
                    frame = null
                    path?.let { java.io.File(it).delete() }
                    command(c, ScreenCaptureService.ACTION_CAPTURE_COMPLETE)
                }) {
                    val started = SystemClock.elapsedRealtime()
                    val pending = CompletableDeferred<String>()
                    frame = pending
                    requestId = started
                    command(c, ScreenCaptureService.ACTION_CAPTURE_NOW)
                    val file = pending.await()
                    path = file
                    // A child of this request: the deadline cancels it.
                    val question = withContext(Dispatchers.Default) {
                        val bitmap = BitmapFactory.decodeFile(file) ?: error("تصویر قابل خواندن نیست.")
                        // ML Kit only ever receives crops, so the full frame is safe to free here.
                        try { recognizer.recognize(bitmap) } finally { bitmap.recycle() }
                    }
                    val ocrMs = SystemClock.elapsedRealtime() - started
                    if (question.options.size < 2) error("گزینه‌ها کامل خوانده نشدند؛ دوباره بزن.")
                    val history = QuizHistoryStore(c)
                    val answer = withContext(Dispatchers.IO) { history.findAnswer(question) }
                        ?: QuizAnalysisClient(BuildConfig.QUIZAI_API_URL).analyze(question)
                    if (answer.optionLabel.equals("UNKNOWN", true) || answer.confidence < 0.35) {
                        show("مطمئن نیستم")
                    } else {
                        val option = question.options.firstOrNull { it.label.equals(answer.optionLabel, true) }
                        show(option?.text ?: answer.answerText, answer.optionBounds)
                    }
                    val networkMs = (answer.requestDurationMs - answer.serverProcessingMs).coerceAtLeast(0L)
                    history.add(question, answer, ocrMs, networkMs, SystemClock.elapsedRealtime() - started)
                }
            } catch (e: TimeoutCancellationException) {
                show("زمان تمام شد؛ دوباره بزن.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(e.message ?: "پردازش ناموفق بود.")
            }
        }
    }

    private fun command(c: Context, action: String) {
        runCatching {
            c.startService(Intent(c, ScreenCaptureService::class.java).setAction(action)
                .putExtra(ScreenCaptureService.EXTRA_REQUEST_ID, requestId))
        }.onFailure { frame?.completeExceptionally(it) }
    }
}

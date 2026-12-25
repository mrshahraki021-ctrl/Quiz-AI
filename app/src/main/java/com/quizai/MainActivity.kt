package com.quizai

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.quizai.analysis.QuestionTextRecognizer
import com.quizai.analysis.QuizHistoryStore
import com.quizai.capture.ScreenCaptureService
import com.quizai.data.QuizAnalysisClient
import com.quizai.domain.QuizAnswer
import com.quizai.domain.QuizQuestion
import com.quizai.overlay.AnswerOverlayService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF142A25)
private val Panel = Color(0xFF203B32)
private val Violet = Color(0xFFFFB27A)
private val Cyan = Color(0xFFA8C39A)
private val Muted = Color(0xFFB8C6B4)
private val White = Color(0xFFFFF5E8)
private val Melon = Color(0xFFF47F67)
private val Leaf = Color(0xFF5F8B69)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl
            ) {
                MaterialTheme(colorScheme = darkColorScheme(
                    primary = Violet, secondary = Cyan, background = Ink,
                    surface = Panel, onPrimary = White, onBackground = White, onSurface = White
                )) { QuizAiApp() }
            }
        }
    }
}

@Composable
private fun QuizAiApp() {
    var tab by remember { mutableIntStateOf(0) }
    var studio by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF1A332B)) {
                listOf(
                    Triple("خانه", Icons.Rounded.Home, 0),
                    Triple("تاریخچه", Icons.Rounded.History, 1),
                    Triple("تنظیمات", Icons.Rounded.Settings, 2)
                ).forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = tab == index && !studio,
                        onClick = { tab = index; studio = false },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(if (studio) "studio" else tab.toString(), label = "navigation") { page ->
                when (page) {
                    "studio" -> StudioScreen(onBack = { studio = false })
                    "1" -> HistoryScreen()
                    "2" -> SettingsScreen()
                    else -> HomeScreen(onStart = { studio = true })
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(onStart: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "logo-pulse")
    val pulse by transition.animateFloat(
        0.96f, 1.04f,
        infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(Modifier.size(54.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("QuizAI", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = White)
                Text("دستیار هوشمند کوییز", fontSize = 12.sp, color = Muted)
            }
            Text("MAJOR EDITION", color = Cyan, fontSize = 10.sp,
                modifier = Modifier.clip(CircleShape).background(Color(0xFF1C2440)).padding(10.dp))
        }
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF355C48), Color(0xFF244638), Color(0xFF9A765A))))
                .border(1.dp, Color.White.copy(alpha = .1f), RoundedCornerShape(30.dp)).padding(22.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Cyan, modifier = Modifier.scale(pulse).size(28.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("همراه هوشمند بازی", color = Cyan, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(18.dp))
                Text("سریع ببین.\nهوشمند پاسخ بگیر.", color = White, fontSize = 27.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(10.dp))
                Text("QuizAI سؤال‌های Major را تشخیص می‌دهد و پاسخ را روی همان بازی، در پنل شناور نشان می‌دهد.", color = Color(0xFFD0D5E8), fontSize = 13.sp, lineHeight = 23.sp)
                Spacer(Modifier.height(22.dp))
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text("شروع دستیار", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.ChevronLeft, null)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("امکانات دستیار", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.CameraAlt, "تشخیص هوشمند سؤال", "بررسی تغییرات صفحه و استخراج متن روی گوشی", Cyan)
        Spacer(Modifier.height(10.dp))
        FeatureCard(Icons.Rounded.AutoAwesome, "تحلیل سریع", "پاسخ تکراری از حافظه محلی؛ سؤال جدید با تحلیل متنی", Violet)
        Spacer(Modifier.height(10.dp))
        FeatureCard(Icons.Rounded.Bolt, "پاسخ روی بازی", "فقط جواب لازم؛ بدون نیاز به خروج از بازی", Color(0xFFFFC56B))
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF294538)).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Shield, null, tint = Cyan)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("حریم خصوصی در اولویت است", color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("ضبط فقط با اجازه و شروع مستقیم تو انجام می‌شود.", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun StudioScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("برای دریافت یک تصویر از صفحه، دکمه زیر را بزن.") }
    var busy by remember { mutableStateOf(false) }
    var monitoring by remember { mutableStateOf(false) }
    var pendingCapturePath by remember { mutableStateOf<String?>(null) }
    var recognized by remember { mutableStateOf<QuizQuestion?>(null) }
    var answer by remember { mutableStateOf<QuizAnswer?>(null) }
    var lastSubmittedText by remember { mutableStateOf("") }
    val recognizer = remember { QuestionTextRecognizer() }
    val history = remember { QuizHistoryStore(context) }

    fun processCapture(path: String) {
        if (busy) {
            pendingCapturePath?.let { runCatching { java.io.File(it).delete() } }
            pendingCapturePath = path
            return
        }
        busy = true
        scope.launch {
            answer = null
            status = "تصویر دریافت شد؛ در حال آماده‌سازی تحلیل…"
            var bitmap: android.graphics.Bitmap? = null
            try {
                bitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
                    ?: error("تصویر دریافت‌شده قابل خواندن نیست.")
                status = "در حال تشخیص متن تصویر…"
                val question = runCatching { recognizer.recognize(bitmap!!) }
                    .getOrElse { QuizQuestion("", emptyList(), "") }
                recognized = question
                val normalizedText = question.rawText.lowercase().replace(Regex("\\s+"), " ").trim()
                if (normalizedText.isBlank()) error("متن انگلیسی سؤال تشخیص داده نشد؛ صفحه را واضح‌تر نمایش بده.")
                if (normalizedText == lastSubmittedText) {
                    status = "این سؤال قبلاً بررسی شده؛ منتظر سؤال جدید هستم."
                    return@launch
                }
                if (question.options.size < 2) error("گزینه‌های سؤال به‌طور کامل تشخیص داده نشدند؛ کمی صبر کن تا متن واضح شود.")

                if (BuildConfig.QUIZAI_API_URL.isBlank()) {
                    val message = "تصویر دریافت شد، اما نشانی سرویس هوش مصنوعی تنظیم نشده است."
                    status = message
                    if (Settings.canDrawOverlays(context)) {
                        val overlayMessage = Intent(context, AnswerOverlayService::class.java)
                            .putExtra(AnswerOverlayService.EXTRA_ANSWER, message)
                        ContextCompat.startForegroundService(context, overlayMessage)
                    }
                } else {
                    status = "متن سؤال تشخیص داده شد؛ در حال دریافت پاسخ سریع…"
                    val result = withContext(Dispatchers.IO) {
                        QuizAnalysisClient(BuildConfig.QUIZAI_API_URL).analyze(question)
                    }
                    val resultAnswer = result.getOrThrow()
                    lastSubmittedText = normalizedText
                    answer = resultAnswer
                    history.add(question.question.ifBlank { question.rawText }, resultAnswer.answerText, resultAnswer.optionLabel)
                    status = if (resultAnswer.optionLabel.equals("UNKNOWN", ignoreCase = true) || resultAnswer.confidence < 0.35) {
                        "تصویر تحلیل شد، اما سؤال یا گزینه‌ها برای پاسخ مطمئن کافی نبودند."
                    } else {
                        "پاسخ آماده شد و در پنل شناور نمایش داده شد."
                    }
                    if (Settings.canDrawOverlays(context)) {
                        val highlightBounds = resultAnswer.optionBounds.takeIf {
                            resultAnswer.confidence >= 0.35 && !resultAnswer.optionLabel.equals("UNKNOWN", ignoreCase = true)
                        }
                        val overlayIntent = Intent(context, AnswerOverlayService::class.java)
                            .putExtra(
                                AnswerOverlayService.EXTRA_ANSWER,
                                if (resultAnswer.optionLabel.equals("UNKNOWN", ignoreCase = true)) {
                                    "پاسخ مطمئن پیدا نشد\n${resultAnswer.explanation}"
                                } else {
                                    "پاسخ: ${resultAnswer.optionLabel} — ${resultAnswer.answerText}\nاطمینان: ${(resultAnswer.confidence * 100).toInt()}٪\n${resultAnswer.explanation}"
                                }
                            )
                            .putExtra(AnswerOverlayService.EXTRA_BOUNDS_LEFT, highlightBounds?.left ?: -1)
                            .putExtra(AnswerOverlayService.EXTRA_BOUNDS_TOP, highlightBounds?.top ?: -1)
                            .putExtra(AnswerOverlayService.EXTRA_BOUNDS_RIGHT, highlightBounds?.right ?: -1)
                            .putExtra(AnswerOverlayService.EXTRA_BOUNDS_BOTTOM, highlightBounds?.bottom ?: -1)
                        ContextCompat.startForegroundService(context, overlayIntent)
                    } else {
                        status = "پاسخ آماده شد؛ برای نمایش پنل روی برنامه‌های دیگر، مجوز پنل شناور را فعال کن."
                    }
                }
            } catch (error: Exception) {
                val message = error.message ?: "در پردازش تصویر خطایی رخ داد."
                status = message
                if (Settings.canDrawOverlays(context)) {
                    val overlayError = Intent(context, AnswerOverlayService::class.java)
                        .putExtra(AnswerOverlayService.EXTRA_ANSWER, message)
                    runCatching { ContextCompat.startForegroundService(context, overlayError) }
                }
            } finally {
                bitmap?.recycle()
                runCatching { java.io.File(path).delete() }
                busy = false
                val nextPath = pendingCapturePath
                pendingCapturePath = null
                if (nextPath != null && monitoring) processCapture(nextPath)
            }
        }
    }

    val captureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            busy = false
            val service = Intent(context, ScreenCaptureService::class.java)
                .putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                .putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            if (Settings.canDrawOverlays(context)) {
                val overlayLoading = Intent(context, AnswerOverlayService::class.java)
                    .putExtra(AnswerOverlayService.EXTRA_ANSWER, "در حال دریافت تصویر از صفحه و تحلیل سؤال…")
                ContextCompat.startForegroundService(context, overlayLoading)
            }
            ContextCompat.startForegroundService(context, service)
            monitoring = true
            status = "پایش خودکار فعال شد؛ با تغییر سؤال، تحلیل جدید انجام می‌شود."
        } else {
            busy = false
            status = "مجوز ضبط صفحه داده نشد."
        }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    ScreenCaptureService.ACTION_CAPTURE_READY -> {
                        val path = intent.getStringExtra(ScreenCaptureService.EXTRA_FILE_PATH)
                        if (!path.isNullOrBlank()) processCapture(path)
                    }
                    ScreenCaptureService.ACTION_CAPTURE_STATUS -> {
                        status = intent.getStringExtra(ScreenCaptureService.EXTRA_ERROR_MESSAGE) ?: "پایش خودکار فعال است."
                        monitoring = true
                    }
                    ScreenCaptureService.ACTION_CAPTURE_STOPPED -> {
                        monitoring = false
                        status = "پایش خودکار متوقف شد."
                    }
                    ScreenCaptureService.ACTION_CAPTURE_FAILED -> {
                        val message = intent.getStringExtra(ScreenCaptureService.EXTRA_ERROR_MESSAGE) ?: "دریافت تصویر ناموفق بود."
                        status = message
                        busy = false
                        if (Settings.canDrawOverlays(context)) {
                            val overlayError = Intent(context, AnswerOverlayService::class.java)
                                .putExtra(AnswerOverlayService.EXTRA_ANSWER, message)
                            ContextCompat.startForegroundService(context, overlayError)
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(ScreenCaptureService.ACTION_CAPTURE_READY)
            addAction(ScreenCaptureService.ACTION_CAPTURE_FAILED)
            addAction(ScreenCaptureService.ACTION_CAPTURE_STATUS)
            addAction(ScreenCaptureService.ACTION_CAPTURE_STOPPED)
        }
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else { @Suppress("DEPRECATION") context.registerReceiver(receiver, filter) }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            recognizer.close()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("فضای تحلیل", color = White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text("بازگشت", color = Cyan, modifier = Modifier.clickable(onClick = onBack).padding(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("یک بار شروع کن؛ QuizAI تا زمان توقف، تغییر سؤال‌ها را خودکار تشخیص می‌دهد.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0xFF355C48), Color(0xFF244638), Color(0xFF9A765A)))).padding(22.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                BrandMark(Modifier.size(72.dp))
                Spacer(Modifier.height(14.dp))
                Text("پایش هوشمند و پیوسته", color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("پس از یک بار تأیید مجوز، تغییر صفحه بررسی می‌شود؛ OCR روی گوشی انجام می‌شود و فقط متن سؤال به هوش مصنوعی می‌رود.", color = Color(0xFFC5CBE0), fontSize = 12.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        busy = true
                        status = "در انتظار تأیید مجوز اشتراک‌گذاری صفحه…"
                        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        captureLauncher.launch(manager.createScreenCaptureIntent())
                    },
                    enabled = !busy && !monitoring,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(17.dp)
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.CameraAlt, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (busy) "در حال پردازش…" else if (monitoring) "پایش فعال است" else "شروع پایش خودکار", fontWeight = FontWeight.Bold)
                }
                if (monitoring) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            context.startService(Intent(context, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
                            monitoring = false
                            status = "درخواست توقف پایش ارسال شد."
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(17.dp)
                    ) {
                        Icon(Icons.Rounded.Stop, null)
                        Spacer(Modifier.width(8.dp))
                        Text("توقف پایش خودکار")
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("وضعیت", color = Cyan, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(status, color = White, fontSize = 13.sp, lineHeight = 21.sp)
            }
        }
        recognized?.let { q ->
            Spacer(Modifier.height(14.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("متن استخراج‌شده", color = Cyan, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(q.rawText.ifBlank { "متنی پیدا نشد." }, color = White, fontSize = 13.sp, lineHeight = 21.sp)
                }
            }
        }
        answer?.let { a ->
            Spacer(Modifier.height(14.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF12352F))) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("پاسخ پیشنهادی: ${a.optionLabel}", color = Color(0xFF8AF0BD), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(a.answerText, color = White)
                    Text(a.explanation, color = Color(0xFFD2E7DD), fontSize = 12.sp)
                    Text("اطمینان: ${(a.confidence * 100).toInt()}٪", color = Color(0xFF8AF0BD), fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun HistoryScreen() {
    val context = LocalContext.current
    val store = remember { QuizHistoryStore(context) }
    var revision by remember { mutableIntStateOf(0) }
    val items = remember(revision) { store.all() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("تاریخچه تحلیل‌ها", color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("پاک‌کردن", color = Cyan, modifier = Modifier.clickable { store.clear(); revision++ }.padding(8.dp))
        }
        Spacer(Modifier.height(16.dp))
        if (items.length() == 0) Text("هنوز تحلیلی ذخیره نشده است.", color = Muted)
        else for (i in items.length() - 1 downTo 0) {
            val item = items.optJSONObject(i) ?: continue
            FeatureCard(Icons.Rounded.CheckCircle, "گزینه ${item.optString("option")}", item.optString("question").ifBlank { item.optString("answer") }, Cyan)
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val majorPrefs = remember { context.getSharedPreferences("major_accessibility", Context.MODE_PRIVATE) }
    var majorText by remember { mutableStateOf(majorPrefs.getString("last_text", "").orEmpty()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp)) {
        Text("تنظیمات", color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        FeatureCard(Icons.Rounded.TextFields, "آزمایش خواندن مستقیم متن Major", "فقط متن قابل مشاهده Football Quiz خوانده می‌شود؛ هیچ گزینه‌ای لمس یا انتخاب نمی‌شود.", Cyan)
        Spacer(Modifier.height(10.dp))
        Button(onClick = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, modifier = Modifier.fillMaxWidth()) { Text("بازکردن تنظیمات دسترس‌پذیری اندروید") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            majorText = majorPrefs.getString("last_text", "").orEmpty()
        }, modifier = Modifier.fillMaxWidth()) { Text("بررسی متن دریافت‌شده از بازی") }
        if (majorText.isBlank()) {
            Text("هنوز متنی از بازی دریافت نشده است. سرویس QuizAI را در تنظیمات دسترس‌پذیری فعال کن، وارد بخش Major شو و دوباره اینجا متن را بررسی کن.", color = Muted, fontSize = 12.sp, lineHeight = 20.sp)
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("متن خوانده‌شده از بازی", color = Cyan, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(majorText, color = White, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        FeatureCard(Icons.Rounded.Security, "مجوز پنل شناور", "برای نمایش پاسخ روی برنامه‌های دیگر", Violet)
        Spacer(Modifier.height(10.dp))
        Button(onClick = {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        }, modifier = Modifier.fillMaxWidth()) { Text("مدیریت مجوز نمایش روی برنامه‌ها") }
        Spacer(Modifier.height(10.dp))
        Text(
            if (Settings.canDrawOverlays(context)) "مجوز پنل شناور فعال است." else "برای دیدن پاسخ روی بازی، ابتدا مجوز پنل شناور را فعال کن.",
            color = if (Settings.canDrawOverlays(context)) Cyan else Muted,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = {
                val testIntent = Intent(context, AnswerOverlayService::class.java)
                    .putExtra(AnswerOverlayService.EXTRA_ANSWER, "پنل شناور QuizAI فعال است.\nاین پیام آزمایشی است؛ پس از تحلیل سؤال، پاسخ واقعی اینجا نمایش داده می‌شود.")
                ContextCompat.startForegroundService(context, testIntent)
            },
            enabled = Settings.canDrawOverlays(context),
            modifier = Modifier.fillMaxWidth()
        ) { Text("آزمایش پنل شناور") }
        Spacer(Modifier.height(12.dp))
        Text("آدرس Backend امن باید پس از انتشار سرویس تنظیم شود. کلید Gemini فقط در Cloudflare Secret می‌ماند و داخل APK قرار نمی‌گیرد.", color = Muted, fontSize = 12.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Melon, Color(0xFFE98B66), Leaf))).border(1.dp, Color.White.copy(alpha = .25f), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = "QuizAI", tint = White, modifier = Modifier.size(29.dp))
        Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).size(7.dp).clip(CircleShape).background(Cyan))
    }
}

@Composable
private fun FeatureCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, description: String, accent: Color) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).border(1.dp, Color.White.copy(alpha = .06f), RoundedCornerShape(20.dp)).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = .13f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(description, color = Muted, fontSize = 10.sp, lineHeight = 16.sp, maxLines = 3)
        }
    }
}

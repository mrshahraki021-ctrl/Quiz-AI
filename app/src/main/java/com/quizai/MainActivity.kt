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

private val Ink = Color(0xFF080D14)
private val Panel = Color(0xFF121D2A)
private val PanelRaised = Color(0xFF1A2939)
private val Violet = Color(0xFFFF936D)
private val Cyan = Color(0xFF91E5D2)
private val Muted = Color(0xFF9BAABD)
private val White = Color(0xFFF4F7FA)
private val Melon = Color(0xFFFF936D)
private val Leaf = Color(0xFFC7F36B)
private val Lime = Color(0xFFC7F36B)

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
            NavigationBar(containerColor = Color(0xFF0D1520), tonalElevation = 0.dp) {
                listOf(
                    Triple("خانه", Icons.Rounded.Home, 0),
                    Triple("تاریخچه", Icons.Rounded.History, 1),
                    Triple("تنظیمات", Icons.Rounded.Settings, 2)
                ).forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = tab == index && !studio,
                        onClick = { tab = index; studio = false },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Lime, selectedTextColor = Lime,
                            indicatorColor = Color(0xFF26372E),
                            unselectedIconColor = Muted, unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF0A111B), Ink, Color(0xFF101D27))))
                .padding(padding)
        ) {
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
    val transition = rememberInfiniteTransition(label = "hero-pulse")
    val pulse by transition.animateFloat(
        0.96f, 1.04f,
        infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(Modifier.size(52.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("QuizAI", color = White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.7).sp)
                Text("MAJOR • SMART ASSISTANT", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }
            Row(
                Modifier.clip(CircleShape).background(Color(0xFF18352B))
                    .border(1.dp, Lime.copy(alpha = .25f), CircleShape).padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Lime))
                Spacer(Modifier.width(7.dp))
                Text("آماده", color = Lime, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(26.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1B3445), Color(0xFF1C302D), Color(0xFF33252D))))
                .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(32.dp)).padding(22.dp)
        ) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 5.dp)
                    .size(104.dp).scale(pulse).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Lime.copy(alpha = .23f), Violet.copy(alpha = .08f), Color.Transparent)))
            )
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bolt, null, tint = Lime, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("FAST AI ENGINE", color = Lime, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.3.sp)
                }
                Spacer(Modifier.height(20.dp))
                Text("هر سؤال، فقط\nیک لمس تا پاسخ.", color = White, fontSize = 30.sp, lineHeight = 39.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(11.dp))
                Text(
                    "سؤال را روی بازی انتخاب کن؛ QuizAI متن را روی گوشی می‌خواند و پاسخ را در پنجره شناور نمایش می‌دهد.",
                    color = Color(0xFFC0CCD8), fontSize = 13.sp, lineHeight = 22.sp
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(19.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 1.dp)
                ) {
                    Icon(Icons.Rounded.RocketLaunch, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("ورود به دستیار", fontWeight = FontWeight.Black, fontSize = 15.sp)
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Rounded.ArrowBack, null, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard(Modifier.weight(1f), Icons.Rounded.CenterFocusStrong, "OCR روی گوشی", "بدون ارسال تصویر", Cyan)
            MetricCard(Modifier.weight(1f), Icons.Rounded.FlashOn, "پاسخ هوشمند", "متن سبک و سریع", Lime)
        }
        Spacer(Modifier.height(25.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ساخته‌شده برای بازی", color = White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text("QUIZAI CORE", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.TouchApp, "یک لمس برای هر سؤال", "تا وقتی دکمه شناور را نزنی، هیچ OCR یا درخواست هوش مصنوعی اجرا نمی‌شود.", Lime)
        Spacer(Modifier.height(10.dp))
        FeatureCard(Icons.Rounded.AutoAwesome, "تحلیل متنی هوشمند", "فقط متن سؤال و گزینه‌ها برای تحلیل ارسال می‌شود؛ نه تصویر صفحه.", Violet)
        Spacer(Modifier.height(10.dp))
        FeatureCard(Icons.Rounded.MyLocation, "انتخاب دقیق گزینه", "پاسخ همراه با موقعیت گزینه برمی‌گردد تا پنل شناور بتواند آن را مشخص کند.", Cyan)
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF14241F))
                .border(1.dp, Leaf.copy(alpha = .18f), RoundedCornerShape(20.dp)).padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Shield, null, tint = Leaf, modifier = Modifier.size(23.dp))
            Spacer(Modifier.width(11.dp))
            Column {
                Text("حریم خصوصی، از ابتدا", color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("تصویر روی دستگاه می‌ماند؛ فقط متن برای تحلیل ارسال می‌شود.", color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color
) {
    Column(
        modifier.clip(RoundedCornerShape(21.dp)).background(Panel)
            .border(1.dp, Color.White.copy(alpha = .06f), RoundedCornerShape(21.dp)).padding(15.dp)
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(13.dp))
        Text(title, color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = Muted, fontSize = 10.sp)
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
    var ocrDurationMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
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
            val totalStartedAt = android.os.SystemClock.elapsedRealtime()
            answer = null
            status = "تصویر دریافت شد؛ در حال آماده‌سازی تحلیل…"
            var bitmap: android.graphics.Bitmap? = null
            try {
                bitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
                    ?: error("تصویر دریافت‌شده قابل خواندن نیست.")
                status = "در حال تشخیص متن تصویر…"
                val ocrStartedAt = android.os.SystemClock.elapsedRealtime()
                val question = runCatching { recognizer.recognize(bitmap!!) }
                    .getOrElse { QuizQuestion("", emptyList(), "") }
                ocrDurationMs = android.os.SystemClock.elapsedRealtime() - ocrStartedAt
                recognized = question
                val normalizedText = question.rawText.lowercase().replace(Regex("\\s+"), " ").trim()
                if (normalizedText.isBlank()) error("متن انگلیسی سؤال تشخیص داده نشد؛ صفحه را واضح‌تر نمایش بده.")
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
                    totalDurationMs = android.os.SystemClock.elapsedRealtime() - totalStartedAt
                    answer = resultAnswer
                    history.add(question.rawText, resultAnswer.answerText, resultAnswer.optionLabel)
                    status = if (resultAnswer.optionLabel.equals("UNKNOWN", ignoreCase = true) || resultAnswer.confidence < 0.35) {
                        "تصویر تحلیل شد، اما سؤال یا گزینه‌ها برای پاسخ مطمئن کافی نبودند."
                    } else {
                        "پاسخ آماده شد و در پنل شناور نمایش داده شد."
                    }
                    if (Settings.canDrawOverlays(context)) {
                        val overlayIntent = Intent(context, AnswerOverlayService::class.java)
                            .putExtra(
                                AnswerOverlayService.EXTRA_ANSWER,
                                if (resultAnswer.optionLabel.equals("UNKNOWN", ignoreCase = true)) "پاسخ نامشخص"
                                else resultAnswer.answerText.ifBlank { resultAnswer.optionLabel }
                            )
                        ContextCompat.startForegroundService(context, overlayIntent)
                    } else {
                        status = "پاسخ آماده شد؛ برای نمایش پنل روی برنامه‌های دیگر، مجوز پنل شناور را فعال کن."
                    }
                }
            } catch (error: Exception) {
                totalDurationMs = android.os.SystemClock.elapsedRealtime() - totalStartedAt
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
                    .putExtra(AnswerOverlayService.EXTRA_ANSWER, "آماده‌ام؛ برای تحلیل سؤال دکمه زیر را بزن.")
                ContextCompat.startForegroundService(context, overlayLoading)
            }
            ContextCompat.startForegroundService(context, service)
            monitoring = true
            status = "آماده است؛ برای هر سؤال، دکمه شناور «تشخیص و پاسخ» را بزن."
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
                        status = intent.getStringExtra(ScreenCaptureService.EXTRA_ERROR_MESSAGE) ?: "آماده دریافت سؤال با دکمه شناور هستم."
                        monitoring = true
                    }
                    ScreenCaptureService.ACTION_CAPTURE_STOPPED -> {
                        monitoring = false
                        status = "دریافت تصویر متوقف شد."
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("فضای دستیار", color = White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                Text("آماده‌سازی یک لمس تا پاسخ", color = Muted, fontSize = 11.sp)
            }
            Text("بازگشت", color = Lime, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onBack).padding(8.dp))
        }
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1B3445), Color(0xFF20362F), Color(0xFF302630))))
                .border(1.dp, Color.White.copy(alpha = .09f), RoundedCornerShape(28.dp)).padding(20.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                BrandMark(Modifier.size(66.dp))
                Spacer(Modifier.height(14.dp))
                Text(if (monitoring) "دستیار فعال است" else "شروع دستیار QuizAI", color = White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(8.dp))
                Text(
                    "بعد از فعال‌سازی، هر بار که دکمه شناور را لمس کنی یک تصویر گرفته می‌شود؛ OCR روی گوشی انجام می‌شود و فقط متن سؤال به هوش مصنوعی می‌رود.",
                    color = Color(0xFFC0CCD8), fontSize = 12.sp, lineHeight = 21.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        busy = true
                        status = "در انتظار تأیید مجوز اشتراک‌گذاری صفحه…"
                        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        captureLauncher.launch(manager.createScreenCaptureIntent())
                    },
                    enabled = !busy && !monitoring,
                    modifier = Modifier.fillMaxWidth().height(55.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp, color = Ink)
                    else Icon(Icons.Rounded.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (busy) "در حال آماده‌سازی…" else if (monitoring) "دستیار فعال است" else "فعال‌سازی دستیار", fontWeight = FontWeight.Black)
                }
                if (monitoring) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            context.startService(Intent(context, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
                            monitoring = false
                            status = "درخواست توقف دستیار ارسال شد."
                        },
                        modifier = Modifier.fillMaxWidth().height(49.dp),
                        shape = RoundedCornerShape(17.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = White)
                    ) {
                        Icon(Icons.Rounded.Stop, null)
                        Spacer(Modifier.width(8.dp))
                        Text("توقف دستیار")
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(21.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .06f))) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (monitoring) Lime else Violet))
                    Spacer(Modifier.width(8.dp))
                    Text("وضعیت سیستم", color = White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(if (monitoring) "READY" else "IDLE", color = if (monitoring) Lime else Muted, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(status, color = Muted, fontSize = 12.sp, lineHeight = 20.sp)
            }
        }
        recognized?.let { q ->
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(21.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("متن استخراج‌شده", color = Cyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(q.rawText.ifBlank { "متنی پیدا نشد." }, color = White, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
        }
        answer?.let { a ->
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17271F)), shape = RoundedCornerShape(23.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Lime.copy(alpha = .24f))) {
                Column(Modifier.fillMaxWidth().padding(17.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("پاسخ تشخیص‌داده‌شده", color = Lime, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${(a.confidence * 100).toInt()}٪ اطمینان", color = Lime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("گزینه ${a.optionLabel}", color = White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    Text(a.answerText, color = Color(0xFFDCE8E0), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (a.explanation.isNotBlank()) {
                        Spacer(Modifier.height(7.dp))
                        Text(a.explanation, color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Divider(color = Color.White.copy(alpha = .10f))
                    Spacer(Modifier.height(11.dp))
                    Text("زمان‌بندی این درخواست", color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        TimingChip(Modifier.weight(1f), "OCR", ocrDurationMs)
                        TimingChip(Modifier.weight(1f), "شبکه", a.requestDurationMs)
                        TimingChip(Modifier.weight(1f), "AI", a.serverProcessingMs)
                    }
                    Spacer(Modifier.height(7.dp))
                    Text("کل زمان: ${"%.2f".format(java.util.Locale.US, totalDurationMs / 1000.0)} ثانیه", color = Lime, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text("تاریخچه", color = White, fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text("مرور پاسخ‌های قبلی QuizAI", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${items.length()} تحلیل ذخیره‌شده", color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("سؤال‌ها فقط روی همین دستگاه نگهداری می‌شوند.", color = Muted, fontSize = 10.sp)
            }
            Text("پاک‌کردن", color = Violet, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { store.clear(); revision++ }.padding(8.dp))
        }
        Spacer(Modifier.height(14.dp))
        if (items.length() == 0) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.History, null, tint = Muted, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("هنوز تحلیلی ثبت نشده است", color = White, fontWeight = FontWeight.Bold)
                    Text("بعد از اولین پاسخ، نتیجه اینجا نمایش داده می‌شود.", color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
                }
            }
        } else {
            for (i in items.length() - 1 downTo 0) {
                val item = items.optJSONObject(i) ?: continue
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .05f))) {
                    Column(Modifier.fillMaxWidth().padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("گزینه ${item.optString("option")}", color = Lime, fontWeight = FontWeight.Black, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.CheckCircle, null, tint = Lime, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(item.optString("question").ifBlank { item.optString("answer") }, color = White, fontSize = 12.sp, lineHeight = 19.sp, maxLines = 4)
                        val answerText = item.optString("answer")
                        if (answerText.isNotBlank()) {
                            Spacer(Modifier.height(5.dp))
                            Text(answerText, color = Muted, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val overlayAllowed = Settings.canDrawOverlays(context)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text("تنظیمات", color = White, fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text("مدیریت دسترسی‌ها و حریم خصوصی", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(20.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.fillMaxWidth().padding(17.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(43.dp).clip(RoundedCornerShape(14.dp)).background(Lime.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Layers, null, tint = Lime)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("نمایش روی برنامه‌های دیگر", color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("برای نمایش پاسخ روی بازی لازم است.", color = Muted, fontSize = 10.sp)
                    }
                    Text(if (overlayAllowed) "فعال" else "خاموش", color = if (overlayAllowed) Lime else Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(15.dp))
                Button(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    },
                    modifier = Modifier.fillMaxWidth().height(49.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
                ) { Text("مدیریت مجوز پنل شناور", fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.ScreenShare, "مجوز ضبط صفحه", "در شروع دستیار، اندروید اجازه اشتراک‌گذاری صفحه را مستقیماً از تو می‌گیرد.", Violet)
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.Lock, "حریم خصوصی", "تصویر صفحه به سرور ارسال نمی‌شود. فقط متن سؤال و گزینه‌ها برای تحلیل ارسال می‌شوند.", Cyan)
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.Speed, "عملکرد و سرعت", "زمان OCR، رفت‌وبرگشت شبکه و پردازش سرور در نتیجه هر سؤال اندازه‌گیری می‌شود.", Lime)
        Spacer(Modifier.height(18.dp))
        OutlinedButton(
            onClick = {
                val testIntent = Intent(context, AnswerOverlayService::class.java).putExtra(AnswerOverlayService.EXTRA_ANSWER, "Liverpool")
                ContextCompat.startForegroundService(context, testIntent)
            },
            enabled = overlayAllowed,
            modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = White)
        ) {
            Icon(Icons.Rounded.Visibility, null)
            Spacer(Modifier.width(8.dp))
            Text("آزمایش پنجره شناور")
        }
    }
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Lime, Color(0xFF75B98A), Violet)))
            .border(1.dp, Color.White.copy(alpha = .28f), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.SportsSoccer, contentDescription = "QuizAI", tint = Ink, modifier = Modifier.size(31.dp))
        Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).size(7.dp).clip(CircleShape).background(White))
    }
}

@Composable
private fun FeatureCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, description: String, accent: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel)
            .border(1.dp, Color.White.copy(alpha = .055f), RoundedCornerShape(20.dp)).padding(15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(description, color = Muted, fontSize = 10.sp, lineHeight = 16.sp, maxLines = 3)
        }
        Icon(Icons.Rounded.ChevronLeft, null, tint = Muted.copy(alpha = .7f), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun TimingChip(modifier: Modifier, label: String, milliseconds: Long) {
    Column(modifier.clip(RoundedCornerShape(13.dp)).background(Color(0xFF0E1B17)).padding(horizontal = 9.dp, vertical = 9.dp)) {
        Text(label, color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text(if (milliseconds > 0) "${milliseconds}ms" else "—", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Black)
    }
}

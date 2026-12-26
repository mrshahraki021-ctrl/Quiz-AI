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
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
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

private val Ink = Color(0xFF060B14)
private val Panel = Color(0xFF0F1A2B)
private val PanelRaised = Color(0xFF17263D)
private val Violet = Color(0xFFFFC857)
private val Cyan = Color(0xFF5CE1E6)
private val Muted = Color(0xFF8FA3BF)
private val White = Color(0xFFF4F7FA)
private val Melon = Color(0xFFFFC857)
private val Leaf = Color(0xFF3DF5A0)
private val Lime = Color(0xFF3DF5A0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        QuizPipeline.init(this)
        window.statusBarColor = android.graphics.Color.rgb(8, 20, 38)
        window.navigationBarColor = android.graphics.Color.rgb(10, 18, 32)
        setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl
            ) {
                MaterialTheme(colorScheme = darkColorScheme(
                    primary = Violet, secondary = Cyan, background = Ink,
                    surface = Panel, onPrimary = Ink, onBackground = White, onSurface = White
                )) { QuizAiApp() }
            }
        }
    }
}

@Composable
private fun QuizAiApp() {
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var studio by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0A1220), tonalElevation = 0.dp) {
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
                            indicatorColor = Color(0xFF12382B),
                            unselectedIconColor = Muted, unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF081426), Ink, Color(0xFF04070D))))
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
    val context = LocalContext.current
    val latestAnswer = remember { QuizHistoryStore(context).latestEntry() }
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
                Modifier.clip(CircleShape).background(Color(0xFF0F3326))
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
                .background(Brush.linearGradient(listOf(Color(0xFF0E3B2E), Color(0xFF0C2A33), Color(0xFF101B3A))))
                .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(32.dp)).padding(22.dp)
        ) {
            Canvas(Modifier.matchParentSize()) {
                val line = Color.White.copy(alpha = .08f)
                val center = Offset(size.width * .12f, size.height * .22f)
                drawCircle(line, size.width * .22f * pulse, center, style = Stroke(2.dp.toPx()))
                drawCircle(Lime.copy(alpha = .5f), 4.dp.toPx(), center)
                drawLine(line, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx())
            }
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
        latestAnswer?.let { latest ->
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel)
                    .border(1.dp, Lime.copy(alpha = .16f), RoundedCornerShape(22.dp)).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, null, tint = Lime, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("آخرین پاسخ", color = White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Text(when { latest.optBoolean("fromCache") -> "حافظه گوشی"; latest.optBoolean("fromEdgeCache") -> "حافظه سرور"; else -> "AI" }, color = Lime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    latest.optString("answer").ifBlank { "گزینه ${latest.optString("option")}" },
                    color = Lime, fontSize = 21.sp, fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "گزینه ${latest.optString("option")}  •  اطمینان ${(latest.optDouble("confidence", 0.0) * 100).toInt()}٪",
                    color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimingChip(Modifier.weight(1f), "متن", latest.optLong("ocrMs"))
                    TimingChip(Modifier.weight(1f), "شبکه", latest.optLong("networkMs"))
                    TimingChip(Modifier.weight(1f), "سرور", latest.optLong("serverMs"))
                    TimingChip(Modifier.weight(1f), "کل", latest.optLong("totalMs"))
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
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF0C2420))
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
    var status by QuizPipeline::status
    var busy by QuizPipeline::busy
    var monitoring by QuizPipeline::monitoring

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
                .background(Brush.linearGradient(listOf(Color(0xFF0E3B2E), Color(0xFF0C2A33), Color(0xFF101B3A))))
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
        Spacer(Modifier.height(16.dp))
        Text(status, color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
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
        Text("${milliseconds.coerceAtLeast(0L)}ms", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Black)
    }
}

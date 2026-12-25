package com.quizai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF090B18)
private val Panel = Color(0xFF151A2D)
private val Violet = Color(0xFF9274FF)
private val Cyan = Color(0xFF66D9E8)
private val Muted = Color(0xFF9AA3BD)
private val White = Color(0xFFF7F7FF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProviderLayout {
                MaterialTheme(colorScheme = darkColorScheme(
                    primary = Violet,
                    secondary = Cyan,
                    background = Ink,
                    surface = Panel,
                    onPrimary = White,
                    onBackground = White,
                    onSurface = White
                )) {
                    QuizAiApp()
                }
            }
        }
    }
}

@Composable
private fun CompositionLocalProviderLayout(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        content()
    }
}

@Composable
private fun QuizAiApp() {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showStudio by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF101426),
                contentColor = White,
                windowInsets = WindowInsets.navigationBars
            ) {
                val tabs = listOf(
                    Triple("خانه", Icons.Rounded.Home, 0),
                    Triple("تاریخچه", Icons.Rounded.History, 1),
                    Triple("تنظیمات", Icons.Rounded.Settings, 2)
                )
                tabs.forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = selectedTab == index && !showStudio,
                        onClick = { selectedTab = index; showStudio = false },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = White,
                            selectedTextColor = Violet,
                            indicatorColor = Violet.copy(alpha = 0.22f),
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = when {
                    showStudio -> "studio"
                    selectedTab == 1 -> "history"
                    selectedTab == 2 -> "settings"
                    else -> "home"
                },
                label = "main-navigation"
            ) { page ->
                when (page) {
                    "studio" -> StudioScreen(onBack = { showStudio = false })
                    "history" -> SimplePage(
                        title = "تاریخچه",
                        subtitle = "جلسه‌های تحلیل‌شده‌ات اینجا نمایش داده می‌شوند.",
                        icon = Icons.Rounded.History
                    )
                    "settings" -> SimplePage(
                        title = "تنظیمات",
                        subtitle = "شخصی‌سازی تجربه QuizAI در نسخه‌های بعدی تکمیل می‌شود.",
                        icon = Icons.Rounded.Settings
                    )
                    else -> HomeScreen(onStart = { showStudio = true })
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(onStart: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "logo-glow")
    val pulse by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BrandMark(Modifier.size(54.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("QuizAI", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = White)
                Text("دستیار هوشمند کوییز", fontSize = 12.sp, color = Muted)
            }
            Box(
                Modifier.clip(CircleShape).background(Color(0xFF1C2440)).padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Cyan))
                    Spacer(Modifier.width(6.dp))
                    Text("نسخه آزمایشی", fontSize = 10.sp, color = Cyan)
                }
            }
        }

        Spacer(Modifier.height(30.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF33245F), Color(0xFF171E3A), Color(0xFF102B3A))))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(30.dp))
                .padding(22.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.scale(pulse).size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Cyan, modifier = Modifier.size(21.dp))
                    }
                    Spacer(Modifier.width(9.dp))
                    Text("هوشمندتر بازی کن", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(18.dp))
                Text("هر سؤال، یک قدم\nبه پاسخ درست نزدیک‌تر", color = White, fontSize = 27.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(10.dp))
                Text("QuizAI برای همراهی در مسابقه‌های دانشی طراحی شده؛ سریع، ساده و متمرکز.", color = Color(0xFFD0D5E8), fontSize = 13.sp, lineHeight = 23.sp)
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = White)
                ) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text("ورود به فضای تحلیل", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.ChevronLeft, null)
                }
            }
        }

        Spacer(Modifier.height(25.dp))
        Text("امکانات دستیار", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.CameraAlt, "دریافت تصویر صفحه", "آماده‌سازی برای خواندن سؤال و گزینه‌ها", Cyan)
        Spacer(Modifier.height(10.dp))
        FeatureCard(Icons.Rounded.AutoAwesome, "تحلیل هوشمند", "بررسی سؤال و پیشنهاد پاسخ با هوش مصنوعی", Violet)
        Spacer(Modifier.height(10.dp))
        FeatureCard(Icons.Rounded.Bolt, "پاسخ سریع", "نمایش نتیجه در پنل شناور و روی گزینه صحیح", Color(0xFFFFC56B))

        Spacer(Modifier.height(20.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF12192B)).padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Shield, null, tint = Cyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("حریم خصوصی در اولویت است", color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("ضبط صفحه فقط با اجازه و شروع مستقیم تو فعال می‌شود.", color = Muted, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Violet, Color(0xFF4D3D91), Color(0xFF176D83))))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = "QuizAI", tint = White, modifier = Modifier.size(29.dp))
        Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).size(7.dp).clip(CircleShape).background(Cyan))
    }
}

@Composable
private fun FeatureCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, description: String, accent: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Panel).border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(20.dp))
            .padding(15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(description, color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
        }
        Icon(Icons.Rounded.CheckCircle, null, tint = accent.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StudioScreen(onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text("فضای تحلیل", color = White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Text("آماده‌سازی دستیار برای دریافت تصویر بازی", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF25204A), Color(0xFF17283A))))
                .padding(22.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BrandMark(Modifier.size(76.dp))
                Spacer(Modifier.height(16.dp))
                Text("موتور تحلیل در حال آماده‌سازی است", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("در این نسخه، دریافت تصویر صفحه و تحلیل هوشمند هنوز فعال نشده‌اند. این بخش پس از تکمیل و آزمایش مجوزهای اندروید فعال خواهد شد.", color = Color(0xFFC5CBE0), fontSize = 12.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("مراحل فعال‌سازی", color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        StepRow("۱", "دریافت اجازه ضبط صفحه", "با تأیید مستقیم کاربر")
        StepRow("۲", "تشخیص متن سؤال و گزینه‌ها", "با پردازش تصویر")
        StepRow("۳", "تحلیل و نمایش پاسخ", "در پنل شناور و روی گزینه")
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(17.dp)) {
            Text("بازگشت به خانه", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StepRow(number: String, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Violet.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Text(number, color = Violet, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SimplePage(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).clip(RoundedCornerShape(24.dp)).background(Violet.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Violet, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(title, color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 22.sp)
    }
}

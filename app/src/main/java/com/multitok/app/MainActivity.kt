package com.multitok.app

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import java.util.Locale

private val Bg = Color(0xFF090A10)
private val Panel = Color(0xFF151722)
private val Panel2 = Color(0xFF1D2030)
private val Accent = Color(0xFF9B7BFF)
private val Muted = Color(0xFF9BA0B3)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent, secondary = Color(0xFF62D7E8), background = Bg,
                surface = Panel, onPrimary = Color.White, onBackground = Color.White,
                onSurface = Color.White
            )) {
                MultiTokScreen()
            }
        }
    }
}

private data class LaunchableApp(val label: String, val packageName: String, val icon: Drawable)

@Composable
private fun MultiTokScreen() {
    val context = LocalContext.current
    var apps by remember { mutableStateOf(emptyList<LaunchableApp>()) }
    var showPicker by remember { mutableStateOf(false) }
    var selectedName by remember { mutableStateOf(SessionStore.selectedName(context) ?: "لم يتم اختيار تطبيق") }
    var selectedPackage by remember { mutableStateOf(SessionStore.selectedPackage(context)) }
    var active by remember { mutableStateOf(SessionStore.active(context)) }
    var paused by remember { mutableStateOf(SessionStore.paused(context)) }
    var targetForeground by remember { mutableStateOf(SessionStore.targetForeground(context)) }
    var speed by remember { mutableStateOf(SessionStore.speed(context)) }
    var count by remember { mutableStateOf(SessionStore.count(context)) }
    var elapsed by remember { mutableStateOf(SessionStore.elapsed(context)) }
    var serviceEnabled by remember { mutableStateOf(isAccessibilityEnabled(context)) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        apps = loadLaunchableApps(context)
        while (true) {
            active = SessionStore.active(context)
            paused = SessionStore.paused(context)
            targetForeground = SessionStore.targetForeground(context)
            count = SessionStore.count(context)
            elapsed = SessionStore.elapsed(context)
            serviceEnabled = isAccessibilityEnabled(context)
            delay(500L)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(44.dp).background(Accent.copy(alpha = 0.18f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                            Text("M", color = Accent, fontSize = 25.sp, fontWeight = FontWeight.Black)
                        }
                        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                            Text("MultiTok", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("تحكم بجلسة واحدة من تطبيقاتك", color = Muted, fontSize = 12.sp)
                        }
                        Box(modifier = Modifier.background(Panel2, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp)) {
                            val stateLabel = when {
                                !active -> "جاهز"
                                paused -> "متوقف مؤقتاً"
                                !targetForeground -> "معلق خارج التطبيق"
                                else -> "يعمل"
                            }
                            Text(stateLabel, color = if (active && !paused && targetForeground) Color(0xFF78D6A1) else Muted, fontSize = 11.sp)
                        }
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("التطبيق المحدد", color = Muted, fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(50.dp).background(Panel2, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                                IconPlaceholder()
                            }
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(selectedName, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(selectedPackage ?: "اختر تطبيقاً مثبتاً على الهاتف", color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(onClick = { showPicker = true }, shape = RoundedCornerShape(12.dp)) { Text("اختيار") }
                        }
                        Button(
                            onClick = {
                                val pkg = selectedPackage
                                if (pkg == null) Toast.makeText(context, "اختر تطبيقاً أولاً", Toast.LENGTH_SHORT).show()
                                else if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                    Toast.makeText(context, "اسمح بالإشعارات لضمان ظهور حالة الجلسة ثم اضغط فتح التطبيق مرة أخرى", Toast.LENGTH_LONG).show()
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else if (!Settings.canDrawOverlays(context)) {
                                    Toast.makeText(context, "اسمح بظهور العدسة العائمة ثم اضغط فتح التطبيق مرة أخرى", Toast.LENGTH_LONG).show()
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}")))
                                } else if (!isAccessibilityEnabled(context)) {
                                    Toast.makeText(context, "فعّل خدمة MultiTok لإيقاف الإيماءات خارج التطبيق المحدد", Toast.LENGTH_LONG).show()
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                } else {
                                    val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                                    if (launch != null) {
                                        SessionForegroundService.command(context, SessionForegroundService.ACTION_PREPARE, targetPackage = pkg)
                                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(launch)
                                    } else Toast.makeText(context, "تعذر فتح التطبيق المحدد", Toast.LENGTH_SHORT).show()
                                }
                            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Panel2)
                        ) {
                            androidx.compose.material3.Icon(Icons.Default.Apps, null, tint = Accent)
                            Text("  فتح التطبيق وإظهار العدسة", color = Color.White)
                        }
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("سرعة التمرير", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("أعلى ↕ أسفل", color = Muted, fontSize = 11.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf(800L to "بطيء", 400L to "متوسط", 200L to "سريع", 100L to "سريع جداً").forEach { (millis, label) ->
                                val chosen = speed == millis
                                Column(
                                    modifier = Modifier.weight(1f).background(if (chosen) Accent.copy(alpha = 0.20f) else Panel2, RoundedCornerShape(12.dp))
                                        .clickable { speed = millis; SessionStore.setSpeed(context, millis) }.padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(label, color = if (chosen) Accent else Color.White, fontSize = 11.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                                    Text("${millis / 1000.0}s", color = Muted, fontSize = 9.sp)
                                }
                            }
                        }
                        Text("فواصل سريعة جداً: 0.8 و0.4 و0.2 و0.1 ثانية. قد تتجاهل بعض التطبيقات الإيماءات المتقاربة أو تدمجها.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("الانتقالات", count.toString(), Icons.Default.Bolt, Modifier.weight(1f))
                    StatCard("مدة الجلسة", formatDuration(elapsed), Icons.Default.Settings, Modifier.weight(1f))
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("التحكم بالجلسة", fontWeight = FontWeight.SemiBold)
                        if (!serviceEnabled) {
                            Text("يلزم تفعيل خدمة إمكانية الوصول حتى يستطيع MultiTok تنفيذ إيماءات التمرير. لن تبدأ الجلسة قبل تفعيلها.", color = Color(0xFFFFC477), fontSize = 11.sp, lineHeight = 17.sp)
                            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, modifier = Modifier.fillMaxWidth()) {
                                Text("فتح إعدادات إمكانية الوصول")
                            }
                        }
                        if (!active) {
                            Text(
                                "افتح التطبيق المحدد أولاً، ثم اضغط «بدء التشغيل» من العدسة العائمة التي تظهر فوقه.",
                                color = Color(0xFFB9A4FF), fontSize = 12.sp, lineHeight = 19.sp
                            )
                        } else {
                            OutlinedButton(onClick = {
                                SessionForegroundService.command(context, if (paused) SessionForegroundService.ACTION_RESUME else SessionForegroundService.ACTION_PAUSE)
                            }, modifier = Modifier.fillMaxWidth(), enabled = active, shape = RoundedCornerShape(13.dp)) {
                                androidx.compose.material3.Icon(if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, null)
                                Text(if (paused) " استئناف الجلسة" else " إيقاف مؤقت")
                            }
                        }
                        OutlinedButton(onClick = { SessionForegroundService.command(context, SessionForegroundService.ACTION_STOP) }, modifier = Modifier.fillMaxWidth(), enabled = active, shape = RoundedCornerShape(13.dp)) {
                            androidx.compose.material3.Icon(Icons.Default.Stop, null)
                            Text(" إنهاء الجلسة")
                        }
                        Divider(color = Panel2)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("إحصائيات الجلسة", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("إعادة ضبط الوقت والعداد", color = Muted, fontSize = 10.sp)
                            }
                            TextButton(onClick = { SessionStore.resetStats(context) }) {
                                androidx.compose.material3.Icon(Icons.Default.Refresh, null, tint = Accent)
                                Text("إعادة ضبط", color = Accent)
                            }
                        }
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel.copy(alpha = 0.8f)), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("ملاحظات التوافق", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("• عدد الانتقالات يسجل إيماءات التمرير التي أكملها Android، وليس عدد المشاهدات.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                        Text("• عند مغادرة التطبيق المختار تتوقف الإيماءات ويتوقف عداد الوقت مؤقتاً، ثم يستأنفان عند العودة إليه.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                        Text("• بعض التطبيقات قد تتجاهل الإيماءات أو تتعامل معها بطريقة مختلفة.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                        Text("• التحكم بصوت التطبيقات الأخرى غير موحد في Android، لذلك لا يوفر هذا الإصدار زر كتم زائفاً.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("اختر تطبيقاً") },
            text = {
                LazyColumn(modifier = Modifier.height(430.dp)) {
                    items(apps, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedName = app.label
                                selectedPackage = app.packageName
                                SessionStore.setSelection(context, app.packageName, app.label)
                                showPicker = false
                            }.padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(bitmap = remember(app.packageName) { app.icon.toBitmap(72, 72).asImageBitmap() }, contentDescription = null, modifier = Modifier.size(36.dp))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(app.label, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                Text(app.packageName, color = Muted, fontSize = 10.sp)
                            }
                            if (app.packageName == selectedPackage) androidx.compose.material3.Icon(Icons.Default.CheckCircle, null, tint = Accent)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPicker = false }) { Text("إغلاق") } },
            containerColor = Panel
        )
    }
}

@Composable
private fun IconPlaceholder() {
    androidx.compose.material3.Icon(Icons.Default.Apps, contentDescription = null, tint = Accent, modifier = Modifier.size(27.dp))
}

@Composable
private fun StatCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(19.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(icon, null, tint = Accent, modifier = Modifier.size(17.dp))
                Text("  $title", color = Muted, fontSize = 11.sp)
            }
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun formatDuration(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0L) / 1000L)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainder = seconds % 60
    return if (hours > 0) String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, remainder)
    else String.format(Locale.getDefault(), "%02d:%02d", minutes, remainder)
}

private fun loadLaunchableApps(context: Context): List<LaunchableApp> {
    val packageManager = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }

    // These are Android framework/control components, not user-facing apps.
    // Preinstalled user-facing apps (for example YouTube or TikTok on devices
    // where the manufacturer marks them as system apps) remain visible when
    // they expose a normal launcher activity.
    val excludedSystemPackages = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.providers.settings",
        "com.android.providers.telephony",
        "com.android.providers.contacts",
        "com.android.providers.downloads",
        "com.android.providers.media",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller"
    )

    val launcherActivities = try {
        if (Build.VERSION.SDK_INT >= 33) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        }
    } catch (_: Exception) {
        emptyList()
    }

    return launcherActivities.asSequence()
        .mapNotNull { resolveInfo -> resolveInfo.activityInfo?.applicationInfo }
        .filter { appInfo ->
            appInfo.enabled &&
                appInfo.packageName != context.packageName &&
                appInfo.packageName !in excludedSystemPackages &&
                appInfo.flags and ApplicationInfo.FLAG_INSTALLED != 0
        }
        .distinctBy { it.packageName }
        .mapNotNull { appInfo ->
            try {
                val launchIntent = packageManager.getLaunchIntentForPackage(appInfo.packageName)
                    ?: return@mapNotNull null
                if (launchIntent.component == null) return@mapNotNull null
                LaunchableApp(
                    label = appInfo.loadLabel(packageManager).toString(),
                    packageName = appInfo.packageName,
                    icon = appInfo.loadIcon(packageManager)
                )
            } catch (_: Exception) {
                null
            }
        }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }
        .toList()
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(context, MultiTokAccessibilityService::class.java).flattenToString()
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return TextUtils.SimpleStringSplitter(':').run {
        setString(enabled)
        any { it.equals(expected, ignoreCase = true) }
    }
}
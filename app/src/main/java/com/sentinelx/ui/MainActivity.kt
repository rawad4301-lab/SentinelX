package com.sentinelx.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sentinelx.data.EventKind
import com.sentinelx.domain.Assessment
import com.sentinelx.domain.RiskLevel
import java.text.DateFormat
import java.util.Date

private val Ink = Color(0xFF070A08)
private val Panel = Color(0xFF101713)
private val PanelRaised = Color(0xFF17211B)
private val Emerald = Color(0xFF00C878)
private val Neon = Color(0xFF7CFFB2)
private val Muted = Color(0xFF9BAAA0)
private val Hairline = Color(0xFF26372D)
private val Danger = Color(0xFFFF626D)
private val Amber = Color(0xFFFFC45C)

private enum class Section(val title: String, val symbol: String) {
    HOME("الرئيسية", "⌂"), DEVICE("الهاتف", "▣"), NETWORK("الشبكة", "⌁"), ACCOUNTS("الحسابات", "◎"), THREATS("الحوادث", "⚑")
}

class MainActivity : ComponentActivity() {
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.rgb(7, 10, 8)), SystemBarStyle.dark(android.graphics.Color.rgb(7, 10, 8)))
        com.sentinelx.data.ScanWorker.schedule(applicationContext)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Emerald, onPrimary = Ink, secondary = Neon,
                background = Ink, surface = Panel, surfaceVariant = PanelRaised,
                onBackground = Color(0xFFEAF2EC), onSurface = Color(0xFFEAF2EC),
                onSurfaceVariant = Muted, outline = Hairline, error = Danger
            )) {
                Surface(Modifier.fillMaxSize(), color = Ink) { SentinelApp() }
            }
        }
    }
}

@Composable
private fun SentinelApp(vm: ScanViewModel = viewModel()) {
    var selected by remember { mutableStateOf(Section.HOME) }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0D120F), contentColor = Neon, tonalElevation = 0.dp) {
                Section.values().forEach { section ->
                    NavigationBarItem(
                        selected = selected == section,
                        onClick = { selected = section },
                        icon = { Text(section.symbol, fontSize = 19.sp, fontWeight = FontWeight.Bold) },
                        label = { Text(section.title, fontSize = 10.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Neon, selectedTextColor = Neon,
                            indicatorColor = Color(0xFF183D2A), unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        when (selected) {
            Section.HOME -> HomeScreen(vm, Modifier.padding(padding), onDevice = { selected = Section.DEVICE }, onThreats = { selected = Section.THREATS })
            Section.DEVICE -> DeviceScreen(vm, Modifier.padding(padding))
            Section.NETWORK -> PlannedScreen(Modifier.padding(padding), "NETWORK GUARDIAN", "حارس الشبكة", "مراقبة الاتصالات وتحليل النطاقات", listOf("تحليل سمعة عناوين IP والنطاقات", "مراقبة DNS عبر اتصال محلي اختياري", "تنبيه عند مطابقة مؤشر تهديد موثوق"), "هذه الوحدة غير منفذة في الإصدار الحالي. لن نعرض اتصالات أو نتائج وهمية.")
            Section.ACCOUNTS -> PlannedScreen(Modifier.padding(padding), "ACCOUNT SHIELD", "درع الحسابات", "مراجعة أمان حساباتك الرقمية", listOf("ربط رسمي عبر OAuth حيثما تدعمه الخدمة", "مراجعة المصادقة الثنائية والجلسات", "إرشادات مباشرة لصفحات الأمان الرسمية"), "لا يوجد ربط حسابات نشط حالياً. لا تدخل كلمات مرورك داخل SENTINEL X.")
            Section.THREATS -> ThreatScreen(vm, Modifier.padding(padding))
        }
    }
}

@Composable
private fun HomeScreen(vm: ScanViewModel, modifier: Modifier, onDevice: () -> Unit, onThreats: () -> Unit) {
    val s = vm.state
    val flagged = s.results.count { it.level >= RiskLevel.MEDIUM }
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 18.dp), contentPadding = PaddingValues(top = 18.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShieldMark(48)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("SENTINEL X", color = Neon, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("YOUR DIGITAL WORLD. DEFENDED.", color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp)
                }
                StatusPill(if (s.scanning) "SCANNING" else if (s.lastScan != null) "SCAN READY" else "NOT SCANNED", if (s.scanning) Amber else Emerald)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(26.dp), border = BorderStroke(1.dp, Hairline)) {
                Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF14281D), Panel, Color(0xFF0C110E)))).padding(20.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("SECURITY COMMAND CENTER", color = Muted, fontSize = 10.sp, letterSpacing = 1.7.sp)
                        Spacer(Modifier.height(15.dp))
                        ShieldMark(104)
                        Spacer(Modifier.height(12.dp))
                        Text(if (s.scanning) "جارٍ فحص الجهاز" else if (s.lastScan == null) "ابدأ أول فحص أمني" else "اكتمل آخر فحص", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text(if (s.lastScan == null) "لم يتم إجراء فحص بعد" else "آخر فحص: ${s.lastScan}", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = vm::scan, enabled = !s.scanning, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Ink)) {
                            Text(if (s.scanning) "يتم الفحص الآن…" else "بدء فحص أمني شامل", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Spacer(Modifier.height(9.dp))
                        Text("النتائج مؤشرات للمراجعة وليست إثباتاً على الاختراق", color = Muted, fontSize = 10.sp)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("التطبيقات المفحوصة", if (s.lastScan == null) "—" else s.results.size.toString(), "APPLICATIONS", Modifier.weight(1f))
                MetricCard("تحتاج مراجعة", if (s.lastScan == null) "—" else flagged.toString(), "REVIEW", Modifier.weight(1f), if (flagged > 0) Amber else Neon)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("الحوادث المفتوحة", vm.openIncidents.size.toString(), "INCIDENTS", Modifier.weight(1f), if (vm.openIncidents.isNotEmpty()) Danger else Neon)
                MetricCard("سجل الأحداث", vm.events.size.toString(), "EVENT LOG", Modifier.weight(1f))
            }
        }
        item { SectionHeader("وحدات الحماية", "SECURITY MODULES") }
        item { ModuleRow("Device Guardian", "فحص التطبيقات والأذونات", "نشط", "▣", Emerald, onDevice) }
        item { ModuleRow("Network Guardian", "تحليل الاتصالات والشبكات", "قيد التطوير", "⌁", Amber) { } }
        item { ModuleRow("Account Shield", "مراجعة أمان الحسابات", "قيد التطوير", "◎", Amber) { } }
        item { ModuleRow("Threat Center", "سجل الحوادث والمؤشرات", "السجل متاح", "⚑", Emerald, onThreats) }
        item {
            s.error?.let { Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF32191B)), shape = RoundedCornerShape(14.dp)) { Text(it, Modifier.padding(14.dp), color = Color(0xFFFFA5AA), fontSize = 12.sp) } }
        }
        item { Text("تصحيح أمان Android: ${vm.securityPatch}", color = Muted, fontSize = 11.sp) }
    }
}

@Composable
private fun DeviceScreen(vm: ScanViewModel, modifier: Modifier) {
    val s = vm.state
    val context = LocalContext.current
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 18.dp), contentPadding = PaddingValues(top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageHeading("DEVICE GUARDIAN", "حماية الجهاز", "تحليل التطبيقات والأذونات ومؤشرات المخاطر") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("المفحوصة", if (s.lastScan == null) "—" else s.results.size.toString(), "SCANNED", Modifier.weight(1f))
                MetricCard("للمراجعة", if (s.lastScan == null) "—" else s.results.count { it.level >= RiskLevel.MEDIUM }.toString(), "FLAGGED", Modifier.weight(1f), Amber)
            }
        }
        item { Button(onClick = vm::scan, enabled = !s.scanning, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Ink)) { Text(if (s.scanning) "جارٍ الفحص…" else "إعادة فحص التطبيقات", fontWeight = FontWeight.Bold) } }
        item { SectionHeader("نتائج تحتاج مراجعة", "RISK ASSESSMENTS") }
        if (s.lastScan == null) item { EmptyPanel("لم يتم إجراء فحص بعد", "ابدأ الفحص لعرض التطبيقات التي تستدعي المراجعة.") }
        else if (s.results.none { it.level != RiskLevel.SAFE }) item { EmptyPanel("لا توجد نتائج مصنفة للمراجعة", "هذا لا يثبت خلو الجهاز من جميع أنواع التهديدات.") }
        items(s.results.filter { it.level != RiskLevel.SAFE }, key = { it.app.packageName }) { AppAssessmentCard(it) }
        item { SectionHeader("مقارنة الفحص السابق", "SCAN DIFFERENCES") }
        item {
            when {
                s.lastScan == null -> EmptyPanel("لا توجد مقارنة", "ستظهر المقارنة بعد إجراء الفحص الأول.")
                s.baseline -> EmptyPanel("تم اعتماد الفحص كمرجع", "سيتم استخدامه لمقارنة التغييرات القادمة.")
                s.changes.isEmpty() -> EmptyPanel("لا تغييرات مرصودة", "لم يرصد الفحص الحالي اختلافاً عن المرجع.")
                else -> Card(colors = CardDefaults.cardColors(containerColor = Panel), border = BorderStroke(1.dp, Hairline)) { Column(Modifier.padding(14.dp)) { s.changes.forEach { Text("• ${it.type.label}: ${it.name} ${it.detail}", color = Color(0xFFE2ECE5), fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp)) } } }
            }
        }
        item { Text("إصدار Android security patch: ${vm.securityPatch}", color = Muted, fontSize = 11.sp) }
    }
}

@Composable
private fun ThreatScreen(vm: ScanViewModel, modifier: Modifier) {
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 18.dp), contentPadding = PaddingValues(top = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageHeading("THREAT CENTER", "مركز الحوادث", "الأحداث الأمنية ومؤشرات المخاطر المسجلة") }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MetricCard("حوادث مفتوحة", vm.openIncidents.size.toString(), "OPEN", Modifier.weight(1f), Danger); MetricCard("كل الأحداث", vm.events.size.toString(), "HISTORY", Modifier.weight(1f)) } }
        if (vm.events.isEmpty()) item { EmptyPanel("لا توجد أحداث مسجلة", "ستظهر هنا نتائج الفحص والتغييرات ومؤشرات الخطر والأخطاء.") }
        items(vm.events, key = { "event-${it.id}" }) { event ->
            val time = DateFormat.getDateTimeInstance().format(Date(event.time))
            val color = if (event.kind == EventKind.THREAT) Danger else Emerald
            Card(colors = CardDefaults.cardColors(containerColor = Panel), border = BorderStroke(1.dp, Hairline), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(event.kind.label, color = color, fontWeight = FontWeight.Bold); Spacer(Modifier.weight(1f)); Text(time, color = Muted, fontSize = 10.sp) }
                    Spacer(Modifier.height(6.dp)); Text(event.appName, fontWeight = FontWeight.SemiBold)
                    Text("${event.type}: ${event.level} • ${event.detail}", color = Muted, fontSize = 12.sp)
                }
            }
        }
        item { OutlinedButton(onClick = vm::deleteData, enabled = !vm.state.scanning, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, Hairline), colors = ButtonDefaults.outlinedButtonColors(contentColor = Muted)) { Text("حذف السجل ومرجع المقارنة") } }
    }
}

@Composable
private fun PlannedScreen(modifier: Modifier, eyebrow: String, title: String, subtitle: String, features: List<String>, note: String) {
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 18.dp), contentPadding = PaddingValues(top = 22.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PageHeading(eyebrow, title, subtitle) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), border = BorderStroke(1.dp, Hairline), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(18.dp)) {
                    StatusPill("NOT CONNECTED", Amber)
                    Spacer(Modifier.height(12.dp))
                    Text("ما الذي ستقدمه هذه الوحدة؟", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(8.dp))
                    features.forEach { Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.Top) { Text("◆", color = Emerald, fontSize = 11.sp); Spacer(Modifier.width(9.dp)); Text(it, color = Color(0xFFDCE7DF), fontSize = 13.sp) } }
                }
            }
        }
        item { Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF282115)), border = BorderStroke(1.dp, Color(0xFF59472A)), shape = RoundedCornerShape(16.dp)) { Text(note, Modifier.padding(16.dp), color = Color(0xFFFFDFA7), fontSize = 12.sp) } }
        item { Text("لن تظهر بيانات مراقبة أو نتائج فحص قبل تنفيذ التكاملات اللازمة واختبارها.", color = Muted, fontSize = 11.sp) }
    }
}

@Composable
private fun AppAssessmentCard(a: Assessment) {
    val context = LocalContext.current
    val levelColor = when (a.level) { RiskLevel.CRITICAL, RiskLevel.HIGH -> Danger; RiskLevel.MEDIUM -> Amber; else -> Emerald }
    Card(colors = CardDefaults.cardColors(containerColor = Panel), border = BorderStroke(1.dp, Hairline), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(15.dp)) {
            Text(a.app.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${a.level.label}  •  ${a.score}/100", color = levelColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp)); Text("أسباب التصنيف", color = Muted, fontSize = 11.sp)
            a.reasons.forEach { Text("• $it", color = Color(0xFFDCE7DF), fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp)) }
            Spacer(Modifier.height(7.dp)); Text("اكتمال البيانات: ${a.confidence.label}", color = Neon, fontSize = 11.sp)
            a.confidenceNotes.forEach { Text("– $it", color = Muted, fontSize = 10.sp) }
            TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.app.packageName, null))) }) { Text("فتح إعدادات التطبيق", color = Neon) }
        }
    }
}

@Composable
private fun PageHeading(eyebrow: String, title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(eyebrow, color = Neon, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
        Text(title, fontSize = 27.sp, fontWeight = FontWeight.Black)
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(subtitle, color = Muted, fontSize = 9.sp, letterSpacing = 1.5.sp) }
}

@Composable
private fun MetricCard(title: String, value: String, tag: String, modifier: Modifier = Modifier, accent: Color = Neon) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Panel), border = BorderStroke(1.dp, Hairline), shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(tag, color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(7.dp)); Text(value, color = accent, fontSize = 27.sp, fontWeight = FontWeight.Black)
            Text(title, color = Color(0xFFDCE7DF), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ModuleRow(title: String, description: String, status: String, symbol: String, accent: Color, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = Panel), border = BorderStroke(1.dp, Hairline), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF193426)), contentAlignment = Alignment.Center) { Text(symbol, color = Neon, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp); Text(description, color = Muted, fontSize = 10.sp) }
            Column(horizontalAlignment = Alignment.End) { Box(Modifier.size(7.dp).clip(CircleShape).background(accent)); Spacer(Modifier.height(4.dp)); Text(status, color = accent, fontSize = 9.sp) }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Box(Modifier.clip(CircleShape).background(color.copy(alpha = 0.12f)).border(1.dp, color.copy(alpha = 0.35f), CircleShape).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(text, color = color, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
    }
}

@Composable
private fun ShieldMark(size: Int) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp)).background(Brush.linearGradient(listOf(Color(0xFF1E5B39), Color(0xFF0B2115)))).border(1.dp, Neon.copy(alpha = 0.65f), RoundedCornerShape((size / 3).dp)), contentAlignment = Alignment.Center) {
        Text("X", color = Neon, fontSize = (size * 0.48f).sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun EmptyPanel(title: String, description: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), border = BorderStroke(1.dp, Hairline), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("◇", color = Emerald, fontSize = 25.sp); Spacer(Modifier.height(6.dp)); Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp); Text(description, color = Muted, fontSize = 11.sp)
        }
    }
}

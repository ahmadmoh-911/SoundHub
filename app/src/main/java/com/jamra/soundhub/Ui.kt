@file:OptIn(ExperimentalMaterial3Api::class)

package com.jamra.soundhub

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ================================================================== الألوان والثيم
object C {
    val bg = Color(0xFF0B0F17)
    val card = Color(0xFF141B26)
    val card2 = Color(0xFF1C2535)
    val acc = Color(0xFF4CC9FF)
    val acc2 = Color(0xFF8B7BFF)
    val ok = Color(0xFF2EE59D)
    val warn = Color(0xFFFFB547)
    val bad = Color(0xFFFF5470)
    val mute = Color(0xFF8B98AD)
    val text = Color(0xFFE8EEF7)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.acc, onPrimary = Color(0xFF00121C), secondary = C.acc2,
            background = C.bg, onBackground = C.text, surface = C.card, onSurface = C.text,
            surfaceVariant = C.card2, onSurfaceVariant = C.mute,
        ),
        content = content,
    )
}

sealed interface Screen {
    data object Home : Screen
    data object Scan : Screen
    data class Detail(val address: String) : Screen
}

// ================================================================== الجذر
@Composable
fun AppRoot(onGranted: () -> Unit) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var granted by remember { mutableStateOf(Bt.hasAllPerms()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = Bt.hasAllPerms()
        if (granted) onGranted()
    }
    LaunchedEffect(Unit) {
        if (granted) onGranted() else launcher.launch(Bt.neededPerms())
    }
    BackHandler(enabled = screen != Screen.Home) {
        if (screen == Screen.Scan) Bt.stopScan()
        screen = Screen.Home
    }
    Surface(Modifier.fillMaxSize(), color = C.bg) {
        if (!granted) {
            PermissionScreen { launcher.launch(Bt.neededPerms()) }
        } else {
            when (val s = screen) {
                Screen.Home -> HomeScreen(
                    onOpen = { screen = Screen.Detail(it) },
                    onScan = { Bt.startScan(); screen = Screen.Scan },
                )
                Screen.Scan -> ScanScreen(
                    onBack = { Bt.stopScan(); screen = Screen.Home },
                    onOpen = { Bt.stopScan(); screen = Screen.Detail(it) },
                )
                is Screen.Detail -> DetailScreen(s.address, onBack = { screen = Screen.Home })
            }
        }
    }
}

// ================================================================== قطع مشتركة
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = C.card),
    ) { Column(Modifier.padding(16.dp)) { content() } }
}

@Composable
fun PanelTitle(t: String) {
    Text(t, color = C.mute, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
fun InfoRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, color = C.mute, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
        Text(v, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
    }
    HorizontalDivider(color = C.card2)
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("→ رجوع", color = C.acc) }
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun StatusDot(on: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (on) C.ok else C.mute))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, color = if (on) C.ok else C.mute)
    }
}

fun batteryColor(b: Int) = when {
    b <= 20 -> C.bad
    b <= 45 -> C.warn
    else -> C.ok
}

@Composable
fun EmojiBadge(emoji: String, size: Int = 46) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(C.card2),
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = (size * 0.48).sp) }
}

fun toast(c: Context, msg: String) = Toast.makeText(c, msg, Toast.LENGTH_SHORT).show()

fun openAppSettings(c: Context) {
    c.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

fun timeAgo(t: Long): String {
    if (t <= 0) return "—"
    val s = (System.currentTimeMillis() - t) / 1000
    return when {
        s < 60 -> "هلأ"
        s < 3600 -> "قبل ${s / 60} دقيقة"
        s < 86400 -> "قبل ${s / 3600} ساعة"
        else -> SimpleDateFormat("d MMM yyyy، h:mm a", Locale("ar")).format(Date(t))
    }
}

// ================================================================== شاشة الصلاحيات
@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmojiBadge("🎧", 88)
        Spacer(Modifier.height(20.dp))
        Text("مركز الصوت", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(
            "عشان أشوف سماعاتك وأجهزتك وأتحكم بالصوت، بدي صلاحية «الأجهزة القريبة» (البلوتوث).",
            color = C.mute, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
            Text("اسمح بالصلاحيات", fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = { openAppSettings(ctx) }) { Text("رفضتها قبل؟ افتح إعدادات التطبيق", color = C.mute) }
    }
}

// ================================================================== الرئيسية
@Composable
fun HomeScreen(onOpen: (String) -> Unit, onScan: () -> Unit) {
    val ctx = LocalContext.current
    val devices by Bt.devices.collectAsState()
    val enabled by Bt.enabled.collectAsState()
    val active by Bt.activeAudio.collectAsState()
    val ver by Profiles.version.collectAsState()
    val engine by SoundEngine.status.collectAsState()

    val bonded = remember(devices, ver) {
        devices.values.filter { it.bonded }
            .sortedWith(compareByDescending<DevInfo> { it.connected }.thenBy { Profiles.displayName(it).lowercase() })
    }
    val activeDev = active?.let { devices[it] }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                EmojiBadge("🎧", 48)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("مركز الصوت", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("كل أجهزة البلوتوث تبعتك بمكان واحد", color = C.mute, fontSize = 13.sp)
                }
            }
        }

        if (!enabled) item {
            Panel {
                Text("🔵 البلوتوث مطفي", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text("شغّله عشان تشوف أجهزتك.", color = C.mute)
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    runCatching { ctx.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                }) { Text("شغّل البلوتوث") }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = C.card2),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text("🔈 الصوت طالع هلأ على", color = C.mute, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    if (activeDev == null) {
                        Text("ما في سماعة أو سبيكر متصل", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("سماعة الجوال الداخلية", color = C.mute, fontSize = 13.sp)
                    } else {
                        val p = remember(activeDev.address, ver) { Profiles.getOrNull(activeDev.address) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EmojiBadge(activeDev.kind.emoji, 52)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(Profiles.displayName(activeDev), fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when {
                                        p == null -> "بدون بروفايل صوت"
                                        !p.enabled -> "البروفايل متوقف"
                                        else -> "بروفايل: ${p.preset}"
                                    },
                                    color = if (p?.enabled == true) C.ok else C.mute, fontSize = 13.sp,
                                )
                            }
                            activeDev.battery?.let { Text("🔋 $it%", color = batteryColor(it), fontWeight = FontWeight.Bold) }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { onOpen(activeDev.address) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("🎚️  عدّل الصوت", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        if (engine.isNotEmpty()) item {
            Panel { Text("⚠️ $engine", color = C.warn, fontSize = 13.sp) }
        }

        item {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("أجهزتي المقترنة", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text("${bonded.count { it.connected }} متصل من ${bonded.size}", color = C.mute, fontSize = 12.sp)
            }
        }

        if (bonded.isEmpty() && enabled) item {
            Panel { Text("ما في أجهزة مقترنة لسا. دوّر على أجهزة جديدة واقترن فيها.", color = C.mute) }
        }

        items(bonded, key = { it.address }) { d ->
            DeviceRow(d, isActive = d.address == active, ver = ver) { onOpen(d.address) }
        }

        item {
            Button(
                onClick = onScan,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("🔍  دوّر على أجهزة جديدة", fontWeight = FontWeight.Bold) }
        }

        item {
            Panel {
                Text("💡 نصيحة لجوالات شاومي وPOCO", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "عشان البروفايلات تتفعّل لحالها لما تشبك أي سماعة: من إعدادات التطبيق فعّل «التشغيل التلقائي»، وخلّي «توفير البطارية» على «بلا قيود».",
                    color = C.mute, fontSize = 13.sp,
                )
                TextButton(onClick = { openAppSettings(ctx) }) { Text("افتح إعدادات التطبيق", color = C.acc) }
            }
        }

        item {
            Text(
                "صُنع بواسطة فريق جمرة 🔥",
                color = C.mute, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
fun DeviceRow(d: DevInfo, isActive: Boolean, ver: Int, showRssi: Boolean = false, onClick: () -> Unit) {
    val name = remember(d.address, d.name, ver) { Profiles.displayName(d) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = C.card),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(d.kind.emoji)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(d.brand, d.kind.label).joinToString(" · "),
                    color = C.mute, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (showRssi) {
                    d.rssi?.let { Text("📶 $it dBm", fontSize = 12.sp, color = C.mute) }
                } else {
                    StatusDot(d.connected, if (isActive) "شغّال" else if (d.connected) "متصل" else "غير متصل")
                }
                d.battery?.let {
                    Spacer(Modifier.height(4.dp))
                    Text("🔋 $it%", fontSize = 12.sp, color = batteryColor(it), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ================================================================== البحث
@Composable
fun ScanScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val devices by Bt.devices.collectAsState()
    val scanning by Bt.scanning.collectAsState()
    val ver by Profiles.version.collectAsState()
    val nearby = remember(devices) {
        devices.values
            .filter { !it.bonded && it.rssi != null && (it.name != it.address || it.brand != null) }
            .sortedByDescending { it.rssi ?: -999 }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("أجهزة قريبة", onBack) {
            if (scanning) {
                CircularProgressIndicator(Modifier.size(20.dp).padding(end = 4.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
            } else {
                TextButton(onClick = { Bt.startScan() }) { Text("🔄 دوّر كمان", color = C.acc) }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    if (scanning) "عم بدوّر… حط السماعة على وضع الاقتران (غالباً بتضغط على زرها أو لمسها 3 ثواني)."
                    else "خلص البحث. كبس على أي جهاز عشان تشوف تفاصيله أو تقترن فيه.",
                    color = C.mute, fontSize = 13.sp,
                )
            }
            if (nearby.isEmpty() && !scanning) item {
                Panel { Text("ما لقيت أجهزة جديدة. تأكد إنه الجهاز بوضع الاقتران وقريب من الجوال.", color = C.mute) }
            }
            items(nearby, key = { it.address }) { d ->
                DeviceRow(d, isActive = false, ver = ver, showRssi = true) { onOpen(d.address) }
            }
        }
    }
}

// ================================================================== تفاصيل الجهاز
@Composable
fun DetailScreen(address: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val devices by Bt.devices.collectAsState()
    val active by Bt.activeAudio.collectAsState()
    val ver by Profiles.version.collectAsState()
    val d = devices[address]
    if (d == null) {
        Column(Modifier.fillMaxSize()) {
            TopBar("الجهاز", onBack)
            Text("الجهاز مش موجود.", color = C.mute, modifier = Modifier.padding(16.dp))
        }
        return
    }
    val isActive = active == address
    val name = remember(d.name, ver) { Profiles.displayName(d) }

    Column(Modifier.fillMaxSize()) {
        TopBar(name, onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---------- الهيدر
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = C.card2),
                ) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmojiBadge(d.kind.emoji, 76)
                        Spacer(Modifier.height(10.dp))
                        Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(listOfNotNull(d.brand, d.kind.label).joinToString(" · "), color = C.mute, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(d.connected, if (isActive) "الصوت طالع عليه" else if (d.connected) "متصل" else "غير متصل")
                            d.battery?.let { Text("🔋 $it%", color = batteryColor(it), fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            // ---------- الصوت
            if (d.isAudio) item { SoundPanel(d, isActive) }

            // ---------- التفاصيل
            item {
                Panel {
                    PanelTitle("📋 تفاصيل الجهاز")
                    InfoRow("الاسم الأصلي", d.name)
                    InfoRow("الشركة", d.brand ?: "غير معروفة")
                    InfoRow("النوع", d.kind.label)
                    d.gatt["رقم الموديل"]?.let { InfoRow("الموديل", it) }
                    InfoRow("عنوان MAC", d.address)
                    InfoRow("تقنية البلوتوث", techLabel(d.tech))
                    InfoRow("الاقتران", if (d.bonded) "مقترن ✅" else "مش مقترن")
                    InfoRow("آخر اتصال", if (d.connected) "متصل هلأ" else timeAgo(Profiles.lastConnected(address)))
                    InfoRow("عدد مرات الاتصال", Profiles.connectCount(address).toString())
                    d.rssi?.let { InfoRow("قوة الإشارة (آخر بحث)", rssiLabel(it)) }
                    d.deviceClass?.let { InfoRow("كود الفئة", "0x%04X".format(it)) }
                    d.manufacturerId?.let { InfoRow("رقم الشركة (BLE)", "0x%04X".format(it)) }
                }
            }

            // ---------- الخدمات
            item {
                Panel {
                    PanelTitle("🧩 شو بيدعم الجهاز")
                    val labels = Services.labelsOf(d)
                    if (labels.isEmpty()) {
                        Text("الجهاز لسا ما بعت قائمة خدماته. اتصل فيه مرة وبتطلع هون.", color = C.mute, fontSize = 13.sp)
                    } else {
                        labels.forEach { Text("• $it", fontSize = 13.5.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                    }
                }
            }

            // ---------- معلومات BLE
            if (d.hasLe || d.kind == Kind.WATCH) item { GattPanel(d) }

            // ---------- الساعة
            if (d.kind == Kind.WATCH) item {
                Panel {
                    PanelTitle("⌚ الساعة / السوار")
                    Text(
                        "بتقدر تقرأ معلومات الساعة الأساسية من فوق (الموديل، الفيرموير، البطارية). " +
                            "التحكم الكامل بساعات شاومي (النبض، الخطوات، الإشعارات) بحتاج «مفتاح تشفير» من حساب شاومي — هاد جاي بالمرحلة الجاية.",
                        color = C.mute, fontSize = 13.sp,
                    )
                }
            }

            // ---------- اسم مستعار
            item { NicknamePanel(d) }

            // ---------- إجراءات
            item {
                Panel {
                    PanelTitle("⚙️ إجراءات")
                    if (d.bonded) {
                        OutlinedButton(
                            onClick = { if (!Bt.unpair(address)) toast(ctx, "ما زبط — امسحه من إعدادات البلوتوث") },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("إلغاء الاقتران", color = C.bad) }
                    } else {
                        Button(
                            onClick = { toast(ctx, if (Bt.pair(address)) "وافق على طلب الاقتران" else "ما قدرت أبدأ الاقتران") },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("🔗 اقترن بالجهاز") }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("إعدادات البلوتوث بالجوال") }
                }
            }
        }
    }
}

@Composable
fun NicknamePanel(d: DevInfo) {
    val ctx = LocalContext.current
    var nick by remember(d.address) { mutableStateOf(Profiles.nickname(d.address) ?: "") }
    Panel {
        PanelTitle("✏️ اسم خاص للجهاز")
        OutlinedTextField(
            value = nick, onValueChange = { nick = it.take(30) },
            singleLine = true, placeholder = { Text(d.name) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = { Profiles.setNickname(d.address, nick); toast(ctx, "انحفظ") }) { Text("احفظ الاسم") }
    }
}

@Composable
fun GattPanel(d: DevInfo) {
    var busy by remember(d.address) { mutableStateOf(false) }
    var msg by remember(d.address) { mutableStateOf<String?>(null) }
    Panel {
        PanelTitle("🔬 معلومات من داخل الجهاز")
        Text("بقرأ «بطاقة المعلومات» اللي الجهاز نفسه بيعطيها: الشركة، الموديل، الفيرموير، والبطارية.", color = C.mute, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        d.gatt.forEach { (k, v) -> InfoRow(k, v) }
        msg?.let { Text("⚠️ $it", color = C.warn, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)) }
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = {
                busy = true
                msg = null
                Bt.readGattInfo(d.address) { err ->
                    busy = false
                    msg = err
                }
            },
            enabled = !busy,
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("عم بقرأ…")
            } else {
                Text(if (d.gatt.isEmpty()) "اقرأ المعلومات" else "اقرأ كمان مرة")
            }
        }
    }
}

// ================================================================== لوحة الصوت
fun freqLabel(hz: Int): String = if (hz >= 1000) {
    val k = hz / 1000.0
    (if (k >= 10) k.roundToInt().toString() else "%.1f".format(Locale.US, k).removeSuffix(".0")) + " كيلو"
} else "$hz هيرتز"

fun dbLabel(mb: Int): String {
    val db = mb / 100.0
    val s = "%.1f".format(Locale.US, db).removeSuffix(".0")
    return if (db > 0) "+$s dB" else "$s dB"
}

@Composable
fun LabeledSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean = true, onChange: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
            Text(valueText, fontSize = 13.sp, color = C.acc, fontWeight = FontWeight.SemiBold)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, enabled = enabled)
    }
}

@Composable
fun SoundPanel(d: DevInfo, isActive: Boolean) {
    val ctx = LocalContext.current
    val info = SoundEngine.eqInfo
    var p by remember(d.address) { mutableStateOf(Profiles.get(d.address).normalized(info.bands)) }
    var dirty by remember(d.address) { mutableStateOf(false) }

    // لما تطلع من الشاشة بدون حفظ، رجّع الصوت للبروفايل المحفوظ
    DisposableEffect(d.address) {
        onDispose {
            if (Bt.activeAudio.value == d.address) SoundEngine.apply(Profiles.getOrNull(d.address))
        }
    }

    fun update(np: SoundProfile) {
        p = np
        dirty = true
        if (isActive) SoundEngine.apply(np)
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🎚️ إعدادات الصوت", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Switch(checked = p.enabled, onCheckedChange = { update(p.copy(enabled = it)) })
        }
        Text(
            if (isActive) "التعديلات بتتسمع فوراً — شغّل أغنية وجرّب."
            else "شبك الجهاز عشان تسمع التعديلات مباشرة. بعد الحفظ بتتفعّل لحالها كل ما يتصل.",
            color = C.mute, fontSize = 12.5.sp,
        )
        if (!info.ok) {
            Spacer(Modifier.height(6.dp))
            Text("⚠️ ما قدرت أقرأ المعادل تبع جوالك، فعم بستخدم 5 نطاقات افتراضية.", color = C.warn, fontSize = 12.sp)
        }

        Spacer(Modifier.height(14.dp))
        Text("القوالب الجاهزة", color = C.mute, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Presets.names) { n ->
                FilterChip(
                    selected = p.preset == n,
                    onClick = { update(Presets.apply(n, p, info)) },
                    label = { Text(n) },
                    enabled = p.enabled,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("المعادل (Equalizer)", color = C.mute, fontSize = 13.sp)
        val range = info.min.toFloat()..info.max.toFloat()
        for (i in 0 until info.bands) {
            val lvl = p.bands.getOrElse(i) { 0 }
            LabeledSlider(freqLabel(info.freqs[i]), dbLabel(lvl), lvl.toFloat(), range, p.enabled) { v ->
                val nb = p.bands.toMutableList().also { it[i] = (v / 50f).roundToInt() * 50 }
                update(p.copy(bands = nb, preset = Presets.CUSTOM))
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = C.card2)
        Spacer(Modifier.height(8.dp))
        LabeledSlider("🥁 البيز", "${p.bass / 10}%", p.bass.toFloat(), 0f..1000f, p.enabled) {
            update(p.copy(bass = it.roundToInt(), preset = Presets.CUSTOM))
        }
        LabeledSlider("📢 رفع الصوت", dbLabel(p.loudness), p.loudness.toFloat(), 0f..1500f, p.enabled) {
            update(p.copy(loudness = (it / 50f).roundToInt() * 50))
        }
        if (p.loudness > 800) Text("انتبه على أذنك وعلى السماعة مع الرفع العالي.", color = C.warn, fontSize = 12.sp)
        LabeledSlider("🌀 صوت محيطي", "${p.virtualizer / 10}%", p.virtualizer.toFloat(), 0f..1000f, p.enabled) {
            update(p.copy(virtualizer = it.roundToInt()))
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = C.card2)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🔊 مستوى صوت تلقائي عند الاتصال", fontSize = 13.5.sp)
                Text("الجوال بيحط الصوت على هالمستوى أول ما يتصل الجهاز", color = C.mute, fontSize = 12.sp)
            }
            Switch(checked = p.volume >= 0, onCheckedChange = { update(p.copy(volume = if (it) 50 else -1)) })
        }
        if (p.volume >= 0) {
            LabeledSlider("المستوى", "${p.volume}%", p.volume.toFloat(), 0f..100f) {
                p = p.copy(volume = it.roundToInt())
                dirty = true
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    Profiles.save(d.address, p)
                    dirty = false
                    toast(ctx, "انحفظ البروفايل ✅")
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = if (dirty) C.acc else C.card2, contentColor = if (dirty) Color(0xFF00121C) else C.text),
            ) { Text(if (dirty) "💾 احفظ" else "محفوظ", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { update(SoundProfile(bands = List(info.bands) { 0 })) },
                modifier = Modifier.weight(1f),
            ) { Text("رجّع للأصل") }
        }
    }
}

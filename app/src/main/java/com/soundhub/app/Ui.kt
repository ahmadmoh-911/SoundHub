@file:OptIn(ExperimentalMaterial3Api::class)

package com.soundhub.app

import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ====================================================================== الألوان
object C {
    val bg = Color(0xFF0D0D0F)
    val card = Color(0xFF17171B)
    val card2 = Color(0xFF222228)
    val line = Color(0xFF2C2C33)
    val acc = Color(0xFFFF7A1A)
    val acc2 = Color(0xFFFFB36B)
    val ok = Color(0xFF35D07F)
    val warn = Color(0xFFFFC043)
    val bad = Color(0xFFFF4D5E)
    val mute = Color(0xFF9A9AA5)
    val text = Color(0xFFF4F4F6)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.acc, onPrimary = Color.Black, secondary = C.acc2,
            background = C.bg, onBackground = C.text, surface = C.card, onSurface = C.text,
            surfaceVariant = C.card2, onSurfaceVariant = C.mute, outline = C.line,
        ),
        content = content,
    )
}

fun kindIcon(k: Kind): ImageVector = when (k) {
    Kind.HEADPHONES -> Icons.Rounded.Headphones
    Kind.SPEAKER -> Icons.Rounded.Speaker
    Kind.WATCH -> Icons.Rounded.Watch
    Kind.PHONE -> Icons.Rounded.PhoneAndroid
    Kind.COMPUTER -> Icons.Rounded.Laptop
    Kind.CAR -> Icons.Rounded.DirectionsCar
    Kind.INPUT -> Icons.Rounded.SportsEsports
    Kind.TV -> Icons.Rounded.Tv
    Kind.HEALTH -> Icons.Rounded.FavoriteBorder
    Kind.OTHER -> Icons.Rounded.Bluetooth
}

fun batteryColor(b: Int) = when {
    b <= 20 -> C.bad
    b <= 40 -> C.warn
    else -> C.ok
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
        s < 3600 -> "قبل ${s / 60} د"
        s < 86400 -> "قبل ${s / 3600} س"
        else -> SimpleDateFormat("d MMM، h:mm a", Locale("ar")).format(Date(t))
    }
}

fun clock(t: Long): String = SimpleDateFormat("EEE d MMM، h:mm a", Locale("ar")).format(Date(t))

// ====================================================================== التنقل
sealed interface Screen {
    data object Home : Screen
    data object Scan : Screen
    data object Stats : Screen
    data class Device(val address: String, val tab: Int = 0) : Screen
}

@Composable
fun AppRoot(onGranted: () -> Unit) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var granted by remember { mutableStateOf(Bt.hasAllPerms()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = Bt.hasAllPerms()
        if (granted) onGranted()
    }
    LaunchedEffect(Unit) { if (granted) onGranted() else launcher.launch(Bt.neededPerms()) }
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
                    go = { a, t -> screen = Screen.Device(a, t) },
                    onScan = { Bt.startScan(); screen = Screen.Scan },
                    onStats = { screen = Screen.Stats },
                )
                Screen.Scan -> ScanScreen(
                    onBack = { Bt.stopScan(); screen = Screen.Home },
                    onOpen = { Bt.stopScan(); screen = Screen.Device(it, 3) },
                )
                Screen.Stats -> StatsScreen(onBack = { screen = Screen.Home }, onOpen = { screen = Screen.Device(it, 2) })
                is Screen.Device -> DeviceScreen(s.address, s.tab, onBack = { screen = Screen.Home })
            }
        }
    }
}

// ====================================================================== قطع مشتركة
@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 18.dp, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = C.card),
    ) { Column(Modifier.padding(padding)) { content() } }
}

@Composable
fun Title(t: String, sub: String? = null) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Text(t, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        sub?.let { Text(it, color = C.mute, fontSize = 12.5.sp) }
    }
}

@Composable
fun InfoRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, color = C.mute, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
        Text(v, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
    }
    HorizontalDivider(color = C.line, thickness = 0.5.dp)
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") }
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun IconBadge(icon: ImageVector, size: Dp = 46.dp, active: Boolean = false) {
    Box(
        Modifier.size(size).clip(CircleShape).background(
            if (active) Brush.linearGradient(listOf(C.acc, Color(0xFFFF4D2E))) else Brush.linearGradient(listOf(C.card2, C.card2)),
        ),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (active) Color.Black else C.text, modifier = Modifier.size(size * 0.5f)) }
}

@Composable
fun StatusDot(on: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (on) C.ok else C.mute))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, color = if (on) C.ok else C.mute)
    }
}

@Composable
fun Chip(text: String, color: Color = C.acc) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** حلقة بطارية. */
@Composable
fun BatteryRing(level: Int?, label: String, charging: Boolean = false, size: Dp = 84.dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = this.size.minDimension * 0.09f
                val inset = sw / 2
                val arcSize = Size(this.size.width - sw, this.size.height - sw)
                drawArc(C.card2, 135f, 270f, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
                if (level != null) {
                    drawArc(batteryColor(level), 135f, 270f * level / 100f, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(level?.let { "$it%" } ?: "—", fontWeight = FontWeight.Bold, fontSize = (size.value * 0.2f).sp)
                if (charging) Icon(Icons.Rounded.Bolt, "بيشحن", tint = C.warn, modifier = Modifier.size(size * 0.18f))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = C.mute, fontSize = 12.sp)
    }
}

@Composable
fun BudsRow(b: BudsBattery, size: Dp = 78.dp) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        BatteryRing(b.left, "اليسار", b.leftCharging, size)
        BatteryRing(b.right, "اليمين", b.rightCharging, size)
        BatteryRing(b.case, "العلبة", b.caseCharging, size)
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(C.card2).padding(14.dp)) {
        Text(label, color = C.mute, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TileGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (k, v) -> StatTile(k, v, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** رسم أعمدة بسيط (بيرسم من اليسار لليمين دايماً). */
@Composable
fun BarChart(values: List<Int>, labels: List<String>, height: Dp = 140.dp, fmt: (Int) -> String = { durationLabel(it) }) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    if (v > 0) Text(fmt(v), fontSize = 9.sp, color = C.mute, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight((v.toFloat() / max * 0.72f).coerceAtLeast(0.02f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(if (i == values.lastIndex) C.acc else C.acc.copy(alpha = 0.45f)),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(labels.getOrElse(i) { "" }, fontSize = 10.sp, color = C.mute, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun HourChart(hours: List<Int>) {
    val max = (hours.maxOrNull() ?: 0).coerceAtLeast(1)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column {
            Canvas(Modifier.fillMaxWidth().height(70.dp)) {
                val w = size.width / 24f
                hours.forEachIndexed { h, v ->
                    val bh = size.height * v / max
                    drawRoundRect(
                        if (v == max && v > 0) C.acc else C.acc.copy(alpha = 0.35f),
                        topLeft = Offset(h * w + w * 0.15f, size.height - bh.coerceAtLeast(2f)),
                        size = Size(w * 0.7f, bh.coerceAtLeast(2f)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
                    )
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("12ص", "6ص", "12ظ", "6م", "12ص").forEachIndexed { i, s ->
                    Text(s, fontSize = 10.sp, color = C.mute, modifier = Modifier.weight(1f), textAlign = if (i == 4) TextAlign.End else TextAlign.Start)
                }
            }
        }
    }
}

@Composable
fun BatteryLine(samples: List<BatteryLog.Sample>) {
    if (samples.size < 2) return
    val t0 = samples.first().t
    val span = (samples.last().t - t0).coerceAtLeast(1)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            for (g in listOf(0f, 0.5f, 1f)) drawLine(C.line, Offset(0f, size.height * g), Offset(size.width, size.height * g), 1f)
            val path = Path()
            samples.forEachIndexed { i, s ->
                val x = size.width * (s.t - t0) / span
                val y = size.height * (1f - s.level / 100f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, C.ok, style = Stroke(4f, cap = StrokeCap.Round))
        }
    }
}

// ====================================================================== المعادل المرسوم
@Composable
fun EqCurve(gains: List<Float>, enabled: Boolean, onChange: (Int, Float) -> Unit) {
    val cb by rememberUpdatedState(onChange)
    var active by remember { mutableIntStateOf(-1) }
    val lineColor = if (enabled) C.acc else C.mute
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column {
            Box(
                Modifier.fillMaxWidth().height(210.dp)
                    .clip(RoundedCornerShape(16.dp)).background(C.card2)
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        val pad = 18.dp.toPx()
                        fun idx(x: Float) = ((x / size.width) * Eq.BANDS).toInt().coerceIn(0, Eq.BANDS - 1)
                        fun db(y: Float): Float {
                            val h = size.height - 2 * pad
                            val v = Eq.MAX_DB - ((y - pad) / h) * (Eq.MAX_DB - Eq.MIN_DB)
                            return ((v * 2).roundToInt() / 2f).coerceIn(Eq.MIN_DB, Eq.MAX_DB)
                        }
                        detectDragGestures(
                            onDragStart = { o -> active = idx(o.x); cb(active, db(o.y)) },
                            onDragEnd = { active = -1 },
                            onDragCancel = { active = -1 },
                        ) { change, _ ->
                            change.consume()
                            if (active >= 0) cb(active, db(change.position.y))
                        }
                    }
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        val pad = 18.dp.toPx()
                        detectTapGestures { o ->
                            val i = ((o.x / size.width) * Eq.BANDS).toInt().coerceIn(0, Eq.BANDS - 1)
                            val h = size.height - 2 * pad
                            val v = Eq.MAX_DB - ((o.y - pad) / h) * (Eq.MAX_DB - Eq.MIN_DB)
                            cb(i, ((v * 2).roundToInt() / 2f).coerceIn(Eq.MIN_DB, Eq.MAX_DB))
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val pad = 18.dp.toPx()
                    val h = size.height - 2 * pad
                    fun y(db: Float) = pad + (Eq.MAX_DB - db) / (Eq.MAX_DB - Eq.MIN_DB) * h
                    val colW = size.width / Eq.BANDS
                    fun x(i: Int) = colW * (i + 0.5f)
                    for (d in listOf(12f, 6f, 0f, -6f, -12f)) {
                        drawLine(if (d == 0f) C.mute.copy(alpha = 0.5f) else C.line, Offset(0f, y(d)), Offset(size.width, y(d)), if (d == 0f) 2f else 1f)
                    }
                    for (i in 0 until Eq.BANDS) drawLine(C.line.copy(alpha = 0.6f), Offset(x(i), pad), Offset(x(i), size.height - pad), 1f)
                    val pts = gains.mapIndexed { i, g -> Offset(x(i), y(g)) }
                    val curve = Path().apply {
                        moveTo(0f, pts.first().y)
                        lineTo(pts.first().x, pts.first().y)
                        for (i in 1 until pts.size) {
                            val p0 = pts[i - 1]
                            val p1 = pts[i]
                            val mx = (p0.x + p1.x) / 2
                            cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
                        }
                        lineTo(size.width, pts.last().y)
                    }
                    val fill = Path().apply {
                        addPath(curve)
                        lineTo(size.width, y(0f))
                        lineTo(0f, y(0f))
                        close()
                    }
                    drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.35f), lineColor.copy(alpha = 0.02f))))
                    drawPath(curve, lineColor, style = Stroke(5f, cap = StrokeCap.Round))
                    pts.forEachIndexed { i, p ->
                        val r = if (i == active) 13f else 9f
                        drawCircle(Color.White, r, p)
                        drawCircle(lineColor, r, p, style = Stroke(4f))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                gains.forEachIndexed { i, g ->
                    val s = (if (g > 0) "+" else "") + (if (g % 1f == 0f) g.toInt().toString() else "%.1f".format(Locale.US, g))
                    Text(s, Modifier.weight(1f), fontSize = 10.5.sp, textAlign = TextAlign.Center, color = if (i == active) C.acc else C.text, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Eq.labels.forEach { Text(it, Modifier.weight(1f), fontSize = 10.sp, textAlign = TextAlign.Center, color = C.mute) }
            }
        }
    }
}

@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    steps: Int = 0,
    hint: String? = null,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                hint?.let { Text(it, color = C.mute, fontSize = 11.5.sp) }
            }
            Text(valueText, fontSize = 13.sp, color = C.acc, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value, onValueChange = onChange, valueRange = range, enabled = enabled, steps = steps,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = C.acc, inactiveTrackColor = C.card2),
        )
    }
}

@Composable
fun AccSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(checkedTrackColor = C.acc, checkedThumbColor = Color.White),
    )
}

// ====================================================================== الصلاحيات
@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(Icons.Rounded.Headphones, 96.dp, active = true)
        Spacer(Modifier.height(24.dp))
        Text("مركز الصوت", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text("عشان أتعرّف على سماعاتك وأتحكم بالصوت، بدي صلاحية «الأجهزة القريبة».", color = C.mute, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Button(onClick = onRequest, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
            Text("اسمح بالصلاحيات", fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = { openAppSettings(ctx) }) { Text("رفضتها قبل؟ افتح إعدادات التطبيق", color = C.mute) }
    }
}

// ====================================================================== الرئيسية
@Composable
fun HomeScreen(go: (String, Int) -> Unit, onScan: () -> Unit, onStats: () -> Unit) {
    val ctx = LocalContext.current
    val devices by Bt.devices.collectAsState()
    val buds by Bt.buds.collectAsState()
    val enabled by Bt.enabled.collectAsState()
    val active by Bt.activeAudio.collectAsState()
    val pv by Profiles.version.collectAsState()
    val bv by BatteryLog.version.collectAsState()
    val engine by SoundEngine.status.collectAsState()

    val bonded = remember(devices, pv) {
        devices.values.filter { it.bonded }
            .sortedWith(compareByDescending<DevInfo> { it.connected }.thenBy { Profiles.displayName(it).lowercase() })
    }
    val hero = active?.let { devices[it] } ?: bonded.firstOrNull { it.connected }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("مركز الصوت", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("سماعاتك وأجهزتك بمكان واحد", color = C.mute, fontSize = 13.sp)
                }
                IconButton(onClick = onStats) { Icon(Icons.Rounded.BarChart, "الإحصائيات") }
                IconButton(onClick = onScan, enabled = enabled) { Icon(Icons.Rounded.Search, "بحث") }
            }
        }

        if (!enabled) item {
            Panel {
                Title("البلوتوث مطفي", "شغّله عشان تشوف أجهزتك")
                Button(onClick = { runCatching { ctx.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } }) { Text("شغّل البلوتوث") }
            }
        }

        item { HeroCard(hero, hero?.let { buds[it.address] }, pv, bv, go) }

        if (engine.isNotEmpty()) item { Panel { Text(engine, color = C.warn, fontSize = 13.sp) } }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text("أجهزتي", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Text("${bonded.count { it.connected }} متصل من ${bonded.size}", color = C.mute, fontSize = 12.sp)
            }
        }
        if (bonded.isEmpty() && enabled) item { Panel { Text("ما في أجهزة مقترنة. كبس 🔍 فوق ودوّر على أجهزة جديدة.", color = C.mute) } }
        items(bonded, key = { it.address }) { d -> DeviceRow(d, d.address == active, buds[d.address], pv) { go(d.address, 0) } }

        item {
            Panel(padding = 16.dp) {
                Text("نصيحة لجوالات شاومي وPOCO", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text("فعّل «التشغيل التلقائي» وخلّي البطارية «بلا قيود» للتطبيق، عشان البروفايلات والإحصائيات تشتغل وهو مسكّر.", color = C.mute, fontSize = 12.5.sp)
                TextButton(onClick = { openAppSettings(ctx) }) { Text("افتح إعدادات التطبيق", color = C.acc) }
            }
        }
    }
}

@Composable
fun HeroCard(d: DevInfo?, b: BudsBattery?, pv: Int, bv: Int, go: (String, Int) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF2A1A10), C.card, C.card)))
                .padding(20.dp),
        ) {
            if (d == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Headphones, 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("ما في جهاز متصل", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("شبك سماعة أو سبيكر وبتطلع هون", color = C.mute, fontSize = 13.sp)
                    }
                }
                return@Column
            }
            val p = remember(d.address, pv) { Profiles.getOrNull(d.address) }
            val budsFresh = b?.takeIf { it.fresh }
            val level = d.battery ?: budsFresh?.average
            val est = remember(d.address, level, bv) { BatteryLog.estimate(d.address, level) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(kindIcon(d.kind), 58.dp, active = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(Profiles.displayName(d), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(d.brand, d.kind.label).joinToString(" · "), color = C.mute, fontSize = 12.5.sp, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    StatusDot(d.connected, "متصل والصوت طالع عليه")
                }
            }
            Spacer(Modifier.height(18.dp))
            if (budsFresh != null) {
                BudsRow(budsFresh, 74.dp)
            } else if (level != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BatteryRing(level, "البطارية", size = 76.dp)
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(est?.let { "بتكفي تقريباً ${durationLabel(it.minutes)}" } ?: "بعد شوية استخدام بتوقعلك قديش بتكفي", fontWeight = FontWeight.SemiBold)
                        est?.let { Text(it.basis, color = C.mute, fontSize = 12.sp) }
                    }
                }
            } else {
                Text("الجهاز ما بيبعت نسبة البطارية", color = C.mute, fontSize = 13.sp)
            }
            if (budsFresh != null && est != null) {
                Spacer(Modifier.height(10.dp))
                Text("بتكفي تقريباً ${durationLabel(est.minutes)} · ${est.basis}", color = C.mute, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(16.dp))
            if (d.isAudio) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = C.acc, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            p == null -> "بدون بروفايل صوت"
                            !p.enabled -> "البروفايل متوقف"
                            else -> "الصوت: ${p.preset}" + if (p.clearBass != 0) " · Clear Bass ${if (p.clearBass > 0) "+" else ""}${p.clearBass}" else ""
                        },
                        fontSize = 13.sp, color = C.text,
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (d.isAudio) {
                    Button(onClick = { go(d.address, 1) }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("الصوت", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(onClick = { go(d.address, 0) }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("التفاصيل", color = C.text)
                }
            }
        }
    }
}

@Composable
fun DeviceRow(d: DevInfo, isActive: Boolean, b: BudsBattery?, pv: Int, showRssi: Boolean = false, onClick: () -> Unit) {
    val name = remember(d.address, d.name, pv) { Profiles.displayName(d) }
    val level = d.battery ?: b?.takeIf { it.fresh }?.average
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = C.card),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(kindIcon(d.kind), 48.dp, active = isActive)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                if (showRssi) {
                    Text(listOfNotNull(d.brand, d.kind.label).joinToString(" · "), color = C.mute, fontSize = 12.sp, maxLines = 1)
                } else {
                    StatusDot(d.connected, if (isActive) "الصوت طالع عليه" else if (d.connected) "متصل" else (d.brand ?: d.kind.label))
                }
            }
            if (showRssi) {
                d.rssi?.let { Text("$it dBm", fontSize = 12.sp, color = C.mute) }
            } else if (level != null) {
                Text("$level%", fontWeight = FontWeight.Bold, color = batteryColor(level))
            }
        }
    }
}

// ====================================================================== البحث
@Composable
fun ScanScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val devices by Bt.devices.collectAsState()
    val scanning by Bt.scanning.collectAsState()
    val pv by Profiles.version.collectAsState()
    val nearby = remember(devices) {
        devices.values.filter { !it.bonded && it.rssi != null && (it.name != it.address || it.brand != null) }
            .sortedByDescending { it.rssi ?: -999 }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("أجهزة قريبة", onBack) {
            if (scanning) CircularProgressIndicator(Modifier.padding(end = 14.dp).size(20.dp), strokeWidth = 2.dp, color = C.acc)
            else IconButton(onClick = { Bt.startScan() }) { Icon(Icons.Rounded.Refresh, "دوّر كمان") }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(
                    if (scanning) "عم بدوّر… حط السماعة على وضع الاقتران (غالباً بتضغط زرها أو بتلمسها 3 ثواني)."
                    else "كبس على أي جهاز عشان تشوف تفاصيله أو تقترن فيه.",
                    color = C.mute, fontSize = 13.sp,
                )
            }
            if (nearby.isEmpty() && !scanning) item { Panel { Text("ما لقيت أجهزة جديدة. تأكد إنه الجهاز بوضع الاقتران وقريب.", color = C.mute) } }
            items(nearby, key = { it.address }) { d -> DeviceRow(d, false, null, pv, showRssi = true) { onOpen(d.address) } }
        }
    }
}

// ====================================================================== الإحصائيات العامة
@Composable
fun StatsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val devices by Bt.devices.collectAsState()
    val uv by Usage.version.collectAsState()
    val pv by Profiles.version.collectAsState()
    val tick by produceState(0) { while (true) { delay(30_000); value++ } }
    val addrs = remember(devices, uv) { Usage.allAddresses() + devices.values.filter { it.bonded }.map { it.address } }
    val all = remember(addrs, uv, tick) { Usage.statsAll(addrs) }
    val ranking = remember(addrs, uv, tick, pv) {
        addrs.map { a -> a to Usage.stats(a) }.filter { it.second.weekMin > 0 }.sortedByDescending { it.second.weekMin }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("تحليل الاستخدام", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Panel {
                    Title("كل الأجهزة", "مجموع وقت الاتصال بالبلوتوث")
                    TileGrid(
                        listOf(
                            "اليوم" to durationLabel(all.todayMin),
                            "آخر 7 أيام" to durationLabel(all.weekMin),
                            "المعدل اليومي" to durationLabel(all.weekMin / 7),
                            "عدد الجلسات" to all.count.toString(),
                        ),
                    )
                    Spacer(Modifier.height(18.dp))
                    BarChart(all.days, all.dayLabels)
                }
            }
            item {
                Panel {
                    Title("أكتر الأجهزة استخداماً", "آخر 7 أيام")
                    if (ranking.isEmpty()) Text("لسا ما في بيانات. الإحصائيات بتتجمع لحالها لما تستخدم أجهزتك.", color = C.mute, fontSize = 13.sp)
                    val top = ranking.firstOrNull()?.second?.weekMin?.coerceAtLeast(1) ?: 1
                    ranking.forEach { (a, st) ->
                        val d = devices[a]
                        Column(Modifier.fillMaxWidth().clickable { onOpen(a) }.padding(vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(kindIcon(d?.kind ?: Kind.OTHER), null, tint = C.mute, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(d?.let { Profiles.displayName(it) } ?: a, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(durationLabel(st.weekMin), color = C.acc, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.card2)) {
                                Box(Modifier.fillMaxWidth(st.weekMin.toFloat() / top).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(C.acc))
                            }
                        }
                    }
                }
            }
            item {
                Panel {
                    Title("أوقات الاستخدام", "آخر 30 يوم")
                    HourChart(all.hours)
                    all.peakHour?.let {
                        Spacer(Modifier.height(10.dp))
                        Text("أكتر وقت بتستخدم فيه أجهزتك: حوالي الساعة ${hourLabel(it)}", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

// ====================================================================== صفحة الجهاز
@Composable
fun DeviceScreen(address: String, initialTab: Int, onBack: () -> Unit) {
    val devices by Bt.devices.collectAsState()
    val active by Bt.activeAudio.collectAsState()
    val pv by Profiles.version.collectAsState()
    val d = devices[address]
    if (d == null) {
        Column(Modifier.fillMaxSize()) {
            TopBar("الجهاز", onBack)
            Text("الجهاز مش موجود.", color = C.mute, modifier = Modifier.padding(16.dp))
        }
        return
    }
    var tab by remember(address) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    val name = remember(d.name, pv) { Profiles.displayName(d) }
    val tabs = listOf("الحالة", "الصوت", "الاستخدام", "معلومات")

    Column(Modifier.fillMaxSize()) {
        TopBar(name, onBack)
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(kindIcon(d.kind), 44.dp, active = d.connected)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull(d.brand, d.kind.label).joinToString(" · "), color = C.mute, fontSize = 12.5.sp)
                StatusDot(d.connected, if (active == address) "الصوت طالع عليه" else if (d.connected) "متصل" else "غير متصل")
            }
        }
        Spacer(Modifier.height(8.dp))
        TabRow(selectedTabIndex = tab, containerColor = C.bg, contentColor = C.acc) {
            tabs.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal) }, unselectedContentColor = C.mute)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (tab) {
                0 -> statusTab(d) { tab = 3 }
                1 -> item { SoundTab(d, active == address) }
                2 -> item { UsageTab(d) }
                else -> infoTab(d)
            }
        }
    }
}

// ---------------------------------------------------------------------- تبويب الحالة
fun LazyListScope.statusTab(d: DevInfo, goLab: () -> Unit) {
    item { BatteryPanel(d, goLab) }
    item { ConnectionPanel(d) }
}

@Composable
fun BatteryPanel(d: DevInfo, goLab: () -> Unit) {
    val buds by Bt.buds.collectAsState()
    val bv by BatteryLog.version.collectAsState()
    val b = buds[d.address]?.takeIf { it.fresh }
    val level = d.battery ?: b?.average
    val est = remember(d.address, level, bv) { BatteryLog.estimate(d.address, level) }
    val hist = remember(d.address, bv) { BatteryLog.recent(d.address) }
    Panel {
        Title("البطارية")
        when {
            b != null -> {
                BudsRow(b)
                Spacer(Modifier.height(8.dp))
                Text("المصدر: ${b.source} · ${timeAgo(b.time)}", color = C.mute, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            level != null -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BatteryRing(level, "الشحن", size = 110.dp) }
            else -> Text(if (d.connected) "الجهاز ما بيبعت نسبة البطارية." else "اتصل بالجهاز عشان تشوف البطارية.", color = C.mute, fontSize = 13.sp)
        }
        if (level != null) {
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card2).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(est?.let { "بتكفي تقريباً ${durationLabel(it.minutes)}" } ?: "لسا بجمع بيانات للتوقع", fontWeight = FontWeight.Bold)
                    Text(est?.let { "${it.basis} · بتنزل ${"%.0f".format(Locale.US, it.ratePerHour)}% بالساعة" } ?: "بعد ربع ساعة استخدام تقريباً بيطلع التوقع", color = C.mute, fontSize = 12.sp)
                }
            }
        }
        if (hist.size >= 2) {
            Spacer(Modifier.height(14.dp))
            Text("آخر 12 ساعة", color = C.mute, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            BatteryLine(hist)
        }
        if (d.kind == Kind.HEADPHONES && b == null && d.connected) {
            Spacer(Modifier.height(12.dp))
            Text(
                "ما ظهر شحن كل فردة والعلبة؟ سماعتك بتستخدم طريقة خاصة فيها. افتح «مختبر البطارية» وساعدني أضيف دعمها.",
                color = C.mute, fontSize = 12.5.sp,
            )
            TextButton(onClick = goLab) { Text("افتح مختبر البطارية", color = C.acc) }
        }
    }
}

@Composable
fun ConnectionPanel(d: DevInfo) {
    val uv by Usage.version.collectAsState()
    val tick by produceState(0) { while (true) { delay(30_000); value++ } }
    val since = remember(d.address, uv, tick) { Usage.openSince(d.address) }
    val st = remember(d.address, uv, tick) { Usage.stats(d.address) }
    Panel {
        Title("الاتصال")
        TileGrid(
            listOf(
                (if (d.connected) "متصل من" else "آخر اتصال") to
                    (if (d.connected && since != null) durationLabel(((System.currentTimeMillis() - since) / 60_000).toInt()) else timeAgo(Profiles.lastConnected(d.address))),
                "استخدام اليوم" to durationLabel(st.todayMin),
            ),
        )
    }
}

// ---------------------------------------------------------------------- تبويب الصوت
@Composable
fun SoundTab(d: DevInfo, isActive: Boolean) {
    val ctx = LocalContext.current
    val engineName by SoundEngine.engineName.collectAsState()
    if (!d.isAudio) {
        Panel { Text("هاد الجهاز مش جهاز صوت، فما في إعدادات صوت إله.", color = C.mute) }
        return
    }
    var p by remember(d.address) { mutableStateOf(Profiles.get(d.address).normalized()) }
    var dirty by remember(d.address) { mutableStateOf(false) }

    DisposableEffect(d.address) {
        onDispose { if (Bt.activeAudio.value == d.address) SoundEngine.apply(Profiles.getOrNull(d.address)) }
    }

    fun update(np: SoundProfile) {
        p = np
        dirty = true
        if (isActive) SoundEngine.apply(np)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("المعادل", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (isActive) "التعديلات بتتسمع فوراً — شغّل أغنية وجرّب" else "شبك الجهاز عشان تسمع مباشرة. بعد الحفظ بيتفعّل لحاله كل ما يتصل",
                        color = C.mute, fontSize = 12.sp,
                    )
                }
                AccSwitch(p.enabled) { update(p.copy(enabled = it)) }
            }
            if (engineName.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Chip(engineName)
            }
            Spacer(Modifier.height(14.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Presets.names) { n ->
                    FilterChip(
                        selected = p.preset == n,
                        onClick = { update(Presets.apply(n, p)) },
                        label = { Text(n) },
                        enabled = p.enabled,
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.acc, selectedLabelColor = Color.Black),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            EqCurve(p.gains, p.enabled) { i, v ->
                if (p.gains[i] != v) update(p.copy(gains = p.gains.toMutableList().also { it[i] = v }, preset = Presets.CUSTOM))
            }
            Spacer(Modifier.height(4.dp))
            Text("اسحب النقاط لفوق وتحت، أو كبس على أي مكان بالرسمة", color = C.mute, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }

        Panel {
            LabeledSlider(
                "Clear Bass", (if (p.clearBass > 0) "+" else "") + p.clearBass, p.clearBass.toFloat(), -10f..10f, p.enabled, steps = 19,
                hint = "بيز عميق ونظيف بدون ما يغطي على الأصوات",
            ) { update(p.copy(clearBass = it.roundToInt())) }
            LabeledSlider("صوت محيطي", "${p.virtualizer}%", p.virtualizer.toFloat(), 0f..100f, p.enabled, hint = "إحساس بإنه الصوت أوسع (أحسن مع السماعات)") {
                update(p.copy(virtualizer = it.roundToInt()))
            }
        }

        Panel {
            Title("إعدادات متقدمة")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("منع التشويش التلقائي", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("بيخفض الصوت شوي لما ترفع البيز، عشان ما يصير تكسير", color = C.mute, fontSize = 11.5.sp)
                }
                AccSwitch(p.antiClip) { update(p.copy(antiClip = it)) }
            }
            Spacer(Modifier.height(6.dp))
            LabeledSlider(
                "Preamp", "%+.1f dB".format(Locale.US, p.preamp), p.preamp, -12f..6f, p.enabled,
                hint = "قوة الصوت قبل المعادل",
            ) { update(p.copy(preamp = (it * 2).roundToInt() / 2f)) }
            HorizontalDivider(color = C.line, modifier = Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("مستوى صوت تلقائي عند الاتصال", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("أول ما يتصل الجهاز بيروح الصوت لهالمستوى", color = C.mute, fontSize = 11.5.sp)
                }
                AccSwitch(p.volume >= 0) { update(p.copy(volume = if (it) 50 else -1)) }
            }
            if (p.volume >= 0) {
                LabeledSlider("المستوى", "${p.volume}%", p.volume.toFloat(), 0f..100f) {
                    p = p.copy(volume = it.roundToInt())
                    dirty = true
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { Profiles.save(d.address, p); dirty = false; toast(ctx, "انحفظ ✅") },
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (dirty) C.acc else C.card2, contentColor = if (dirty) Color.Black else C.text),
            ) { Text(if (dirty) "احفظ" else "محفوظ", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { update(SoundProfile()) },
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("رجّع للأصل", color = C.text) }
        }
    }
}

// ---------------------------------------------------------------------- تبويب الاستخدام
@Composable
fun UsageTab(d: DevInfo) {
    val uv by Usage.version.collectAsState()
    val tick by produceState(0) { while (true) { delay(30_000); value++ } }
    val st = remember(d.address, uv, tick) { Usage.stats(d.address) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Panel {
            Title("ملخص الاستخدام")
            TileGrid(
                listOf(
                    "اليوم" to durationLabel(st.todayMin),
                    "آخر 7 أيام" to durationLabel(st.weekMin),
                    "المجموع" to durationLabel(st.totalMin),
                    "عدد مرات الاتصال" to st.count.toString(),
                    "متوسط الجلسة" to durationLabel(st.avgMin),
                    "أطول جلسة" to durationLabel(st.longestMin),
                ),
            )
        }
        Panel {
            Title("آخر 7 أيام")
            BarChart(st.days, st.dayLabels)
        }
        Panel {
            Title("أوقات الاستخدام", "آخر 30 يوم")
            HourChart(st.hours)
            st.peakHour?.let {
                Spacer(Modifier.height(10.dp))
                Text("غالباً بتستخدمه حوالي الساعة ${hourLabel(it)}", fontSize = 13.sp)
            }
        }
        Panel {
            Title("آخر الجلسات")
            if (st.recent.isEmpty()) Text("لسا ما في جلسات مسجّلة.", color = C.mute, fontSize = 13.sp)
            st.recent.forEach { InfoRow(clock(it.start), durationLabel(it.minutes)) }
        }
    }
}

// ---------------------------------------------------------------------- تبويب المعلومات
fun LazyListScope.infoTab(d: DevInfo) {
    item {
        Panel {
            Title("تفاصيل الجهاز")
            InfoRow("الاسم الأصلي", d.name)
            InfoRow("الشركة", d.brand ?: "غير معروفة")
            InfoRow("النوع", d.kind.label)
            d.gatt["رقم الموديل"]?.let { InfoRow("الموديل", it) }
            InfoRow("عنوان MAC", d.address)
            InfoRow("تقنية البلوتوث", techLabel(d.tech))
            InfoRow("الاقتران", if (d.bonded) "مقترن" else "مش مقترن")
            InfoRow("عدد مرات الاتصال", Profiles.connectCount(d.address).toString())
            d.rssi?.let { InfoRow("قوة الإشارة (آخر بحث)", rssiLabel(it)) }
            d.deviceClass?.let { InfoRow("كود الفئة", "0x%04X".format(it)) }
            d.manufacturerId?.let { InfoRow("رقم الشركة (BLE)", "0x%04X".format(it)) }
        }
    }
    item {
        Panel {
            Title("شو بيدعم الجهاز")
            val labels = Services.labelsOf(d)
            if (labels.isEmpty()) Text("الجهاز لسا ما بعت قائمة خدماته. اتصل فيه مرة وبتطلع هون.", color = C.mute, fontSize = 13.sp)
            labels.forEach { Text("•  $it", fontSize = 13.5.sp, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
    if (d.hasLe || d.kind == Kind.WATCH) item { GattPanel(d) }
    if (d.kind == Kind.HEADPHONES) item { BatteryLab() }
    item { NicknamePanel(d) }
    item { ActionsPanel(d) }
}

@Composable
fun GattPanel(d: DevInfo) {
    var busy by remember(d.address) { mutableStateOf(false) }
    var msg by remember(d.address) { mutableStateOf<String?>(null) }
    Panel {
        Title("معلومات من داخل الجهاز", "الشركة، الموديل، الفيرموير، والبطارية — من بطاقة معلومات الجهاز نفسه")
        d.gatt.forEach { (k, v) -> InfoRow(k, v) }
        msg?.let { Text(it, color = C.warn, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)) }
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = {
                busy = true
                msg = null
                Bt.readGattInfo(d.address) { err -> busy = false; msg = err }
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

@Composable
fun BatteryLab() {
    val ctx = LocalContext.current
    val adverts by Bt.adverts.collectAsState()
    val capturing by Bt.capturing.collectAsState()
    val list = remember(adverts) { adverts.values.sortedByDescending { it.rssi }.take(8) }
    Panel {
        Title("مختبر البطارية", "لإضافة دعم شحن كل فردة لسماعتك")
        Text(
            "1) افصل السماعة وحطها بالعلبة جنب الجوال.\n2) كبس «ابدأ» وافتح غطا العلبة.\n3) كبس «انسخ النتيجة» وابعتلي ياها.",
            color = C.mute, fontSize = 12.5.sp,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { Bt.captureAdverts() }, enabled = !capturing) { Text(if (capturing) "عم بلتقط…" else "ابدأ (20 ثانية)") }
            OutlinedButton(onClick = {
                val text = list.joinToString("\n\n") { "${it.name ?: "?"} [${it.address}] ${it.rssi}dBm\n${it.data}" }
                val cm = ctx.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("SoundHub battery lab", text))
                toast(ctx, "انسخت")
            }, enabled = list.isNotEmpty()) { Text("انسخ النتيجة", color = C.text) }
        }
        if (list.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SelectionContainer {
                Column {
                    list.forEach { a ->
                        Text("${a.name ?: "بدون اسم"} · ${a.rssi} dBm", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        Text(a.data, color = C.mute, fontSize = 11.sp, modifier = Modifier.padding(bottom = 8.dp))
                    }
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
        Title("اسم خاص للجهاز")
        OutlinedTextField(value = nick, onValueChange = { nick = it.take(30) }, singleLine = true, placeholder = { Text(d.name) }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Button(onClick = { Profiles.setNickname(d.address, nick); toast(ctx, "انحفظ") }) { Text("احفظ الاسم") }
    }
}

@Composable
fun ActionsPanel(d: DevInfo) {
    val ctx = LocalContext.current
    Panel {
        Title("إجراءات")
        if (d.bonded) {
            OutlinedButton(onClick = { if (!Bt.unpair(d.address)) toast(ctx, "ما زبط — امسحه من إعدادات البلوتوث") }, modifier = Modifier.fillMaxWidth()) {
                Text("إلغاء الاقتران", color = C.bad)
            }
        } else {
            Button(onClick = { toast(ctx, if (Bt.pair(d.address)) "وافق على طلب الاقتران" else "ما قدرت أبدأ الاقتران") }, modifier = Modifier.fillMaxWidth()) {
                Text("اقترن بالجهاز")
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } }, modifier = Modifier.fillMaxWidth()) {
            Text("إعدادات البلوتوث بالجوال", color = C.text)
        }
    }
}

package com.soundhub.app

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/** شحن كل فردة + العلبة (من إعلانات BLE اللي بتبعتها السماعة). */
data class BudsBattery(
    val left: Int?,
    val right: Int?,
    val case: Int?,
    val leftCharging: Boolean = false,
    val rightCharging: Boolean = false,
    val caseCharging: Boolean = false,
    val source: String,
    val time: Long = System.currentTimeMillis(),
) {
    val fresh: Boolean get() = System.currentTimeMillis() - time < 5 * 60_000
    val average: Int? get() = listOfNotNull(left, right).takeIf { it.isNotEmpty() }?.let { it.sum() / it.size }
}

/** فك تشفير إعلانات البطارية المعروفة. */
object BudsDecoder {
    /** Apple AirPods / Beats — بيانات الشركة 0x004C من نوع 0x07. */
    fun fromApple(data: ByteArray): BudsBattery? {
        if (data.size < 8 || data[0].toInt() != 0x07) return null
        val hex = data.joinToString("") { "%02x".format(it) }
        return try {
            val flip = (hex[10].digitToInt(16) and 0x02) == 0
            val l = hex[if (flip) 12 else 13].digitToInt(16)
            val r = hex[if (flip) 13 else 12].digitToInt(16)
            val c = hex[15].digitToInt(16)
            val chg = hex[14].digitToInt(16)
            fun pct(v: Int) = if (v in 0..10) v * 10 else null
            BudsBattery(
                left = pct(l), right = pct(r), case = pct(c),
                leftCharging = (chg and (if (flip) 1 else 2)) != 0,
                rightCharging = (chg and (if (flip) 2 else 1)) != 0,
                caseCharging = (chg and 4) != 0,
                source = "Apple",
            ).takeIf { it.left != null || it.right != null || it.case != null }
        } catch (_: Throwable) {
            null
        }
    }

    /** Google Fast Pair — حقل "Battery Notification" (مدعوم بسماعات كتير: Sony، JBL، Soundcore، Pixel، Redmi…). */
    fun fromFastPair(sd: ByteArray): BudsBattery? {
        if (sd.size < 4) return null
        var i = 1 // أول بايت = النسخة والأعلام
        while (i < sd.size) {
            val hdr = sd[i].toInt() and 0xFF
            val len = hdr shr 4
            val type = hdr and 0x0F
            if ((type == 3 || type == 4) && len in 1..3 && i + len < sd.size) {
                val v = (1..len).map { sd[i + it].toInt() and 0xFF }
                fun lvl(b: Int?) = b?.let { x -> (x and 0x7F).takeIf { it <= 100 } }
                fun chg(b: Int?) = b != null && (b and 0x80) != 0
                return BudsBattery(
                    left = lvl(v.getOrNull(0)), right = lvl(v.getOrNull(1)), case = lvl(v.getOrNull(2)),
                    leftCharging = chg(v.getOrNull(0)), rightCharging = chg(v.getOrNull(1)), caseCharging = chg(v.getOrNull(2)),
                    source = "Fast Pair",
                ).takeIf { it.left != null || it.right != null || it.case != null }
            }
            i += 1 + len
        }
        return null
    }
}

/** سجل البطارية لكل جهاز + توقع كم بتكفي. */
object BatteryLog {
    private lateinit var prefs: SharedPreferences
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    data class Sample(val t: Long, val level: Int)
    data class Estimate(val minutes: Int, val ratePerHour: Double, val basis: String)

    fun init(c: Context) {
        prefs = c.getSharedPreferences("battery", Context.MODE_PRIVATE)
    }

    fun samples(addr: String): List<Sample> {
        val arr = try { JSONArray(prefs.getString("b_$addr", "[]")) } catch (_: Throwable) { JSONArray() }
        return List(arr.length()) { i ->
            val a = arr.getJSONArray(i)
            Sample(a.getLong(0), a.getInt(1))
        }
    }

    fun add(addr: String, level: Int) {
        if (!::prefs.isInitialized || level !in 0..100) return
        val list = samples(addr).toMutableList()
        val last = list.lastOrNull()
        val now = System.currentTimeMillis()
        // نسجّل إذا تغيّر الشحن أو مرّ 5 دقايق
        if (last != null && last.level == level && now - last.t < 5 * 60_000) return
        // ارتفاع بالشحن = شحن → بنحدّث المعدّل التاريخي قبل ما نبلّش من جديد
        if (last != null && level > last.level + 3) closeRun(addr, list)
        list += Sample(now, level)
        val trimmed = list.takeLast(400)
        val arr = JSONArray()
        trimmed.forEach { arr.put(JSONArray().put(it.t).put(it.level)) }
        prefs.edit().putString("b_$addr", arr.toString()).apply()
        _version.value++
    }

    /** آخر فترة تفريغ متواصلة (بدون شحن وبدون انقطاع أكتر من 30 دقيقة). */
    private fun currentRun(list: List<Sample>): List<Sample> {
        if (list.isEmpty()) return emptyList()
        val run = ArrayList<Sample>()
        for (i in list.indices.reversed()) {
            val s = list[i]
            val next = run.firstOrNull()
            if (next != null && (s.level < next.level - 1 || next.t - s.t > 30 * 60_000)) break
            run.add(0, s)
        }
        return run
    }

    private fun runRate(run: List<Sample>): Double? {
        if (run.size < 2) return null
        val first = run.first()
        val last = run.last()
        val hours = (last.t - first.t) / 3_600_000.0
        val drop = first.level - last.level
        if (hours < 0.15 || drop < 3) return null
        return drop / hours
    }

    private fun closeRun(addr: String, list: List<Sample>) {
        val rate = runRate(currentRun(list)) ?: return
        val old = prefs.getFloat("r_$addr", -1f)
        val ema = if (old <= 0f) rate else old * 0.6 + rate * 0.4
        prefs.edit().putFloat("r_$addr", ema.toFloat()).apply()
    }

    fun estimate(addr: String, current: Int?): Estimate? {
        if (current == null || !::prefs.isInitialized) return null
        val list = samples(addr)
        val session = runRate(currentRun(list))
        val hist = prefs.getFloat("r_$addr", -1f).toDouble().takeIf { it > 0 }
        val (rate, basis) = when {
            session != null && hist != null -> (session * 0.6 + hist * 0.4) to "حسب استخدامك هلأ ومعدلك المعتاد"
            session != null -> session to "حسب استخدامك بهالجلسة"
            hist != null -> hist to "حسب معدل استخدامك المعتاد"
            else -> return null
        }
        if (rate <= 0.0) return null
        return Estimate(((current / rate) * 60).toInt(), rate, basis)
    }

    /** نقاط آخر 12 ساعة للرسم. */
    fun recent(addr: String, hours: Int = 12): List<Sample> {
        val since = System.currentTimeMillis() - hours * 3_600_000L
        return samples(addr).filter { it.t >= since }
    }
}

fun durationLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m د"
        m == 0 -> "$h س"
        else -> "$h س $m د"
    }
}

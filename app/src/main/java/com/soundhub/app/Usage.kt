package com.soundhub.app

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.util.Calendar

/** تسجيل جلسات الاتصال بكل جهاز وتحليلها. */
object Usage {
    private lateinit var prefs: SharedPreferences
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    data class Session(val start: Long, val end: Long) {
        val minutes: Int get() = ((end - start) / 60_000).toInt()
    }

    data class Stats(
        val todayMin: Int,
        val weekMin: Int,
        val totalMin: Int,
        val count: Int,
        val avgMin: Int,
        val longestMin: Int,
        val days: List<Int>,      // آخر 7 أيام (الأقدم أولاً) بالدقايق
        val dayLabels: List<String>,
        val hours: List<Int>,     // توزيع الاستخدام على ساعات اليوم (دقايق)
        val peakHour: Int?,
        val recent: List<Session>,
    )

    fun init(c: Context) {
        prefs = c.getSharedPreferences("usage", Context.MODE_PRIVATE)
        // جلسات ضلّت مفتوحة لما انسكّر التطبيق → بنسكّرها عند آخر نبضة
        val e = prefs.edit()
        for (k in prefs.all.keys.filter { it.startsWith("o_") }) {
            val addr = k.removePrefix("o_")
            val start = prefs.getLong(k, 0)
            val hb = prefs.getLong("h_$addr", start)
            e.remove(k)
            if (hb - start >= 60_000) appendSession(addr, Session(start, hb), e)
        }
        e.apply()
    }

    private fun load(addr: String): List<Session> {
        val arr = try { JSONArray(prefs.getString("s_$addr", "[]")) } catch (_: Throwable) { JSONArray() }
        return List(arr.length()) { i -> arr.getJSONArray(i).let { Session(it.getLong(0), it.getLong(1)) } }
    }

    private fun appendSession(addr: String, s: Session, e: SharedPreferences.Editor) {
        val list = (load(addr) + s).takeLast(1500)
        val arr = JSONArray()
        list.forEach { arr.put(JSONArray().put(it.start).put(it.end)) }
        e.putString("s_$addr", arr.toString())
    }

    fun isOpen(addr: String) = ::prefs.isInitialized && prefs.contains("o_$addr")
    fun openSince(addr: String): Long? = if (isOpen(addr)) prefs.getLong("o_$addr", 0) else null

    fun start(addr: String) {
        if (!::prefs.isInitialized || isOpen(addr)) return
        val now = System.currentTimeMillis()
        prefs.edit().putLong("o_$addr", now).putLong("h_$addr", now).apply()
        _version.value++
    }

    fun end(addr: String) {
        if (!::prefs.isInitialized || !isOpen(addr)) return
        val start = prefs.getLong("o_$addr", 0)
        val e = prefs.edit().remove("o_$addr")
        val now = System.currentTimeMillis()
        if (now - start >= 30_000) appendSession(addr, Session(start, now), e)
        e.apply()
        _version.value++
    }

    /** نبضة كل دقيقة للجلسات المفتوحة (عشان لو انسكّر التطبيق فجأة). */
    fun heartbeat(addrs: Collection<String>) {
        if (!::prefs.isInitialized) return
        val now = System.currentTimeMillis()
        val e = prefs.edit()
        addrs.filter { isOpen(it) }.forEach { e.putLong("h_$it", now) }
        e.apply()
    }

    fun allAddresses(): Set<String> = if (!::prefs.isInitialized) emptySet()
    else prefs.all.keys.filter { it.startsWith("s_") || it.startsWith("o_") }.map { it.substring(2) }.toSet()

    /** الجلسات المسجلة + الجلسة الحالية لو مفتوحة. */
    fun sessions(addr: String): List<Session> {
        if (!::prefs.isInitialized) return emptyList()
        val list = load(addr).toMutableList()
        openSince(addr)?.let { list += Session(it, System.currentTimeMillis()) }
        return list
    }

    private fun dayStart(offsetDays: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, -offsetDays)
    }.timeInMillis

    private fun overlapMin(s: Session, from: Long, to: Long): Int {
        val a = maxOf(s.start, from)
        val b = minOf(s.end, to)
        return if (b > a) ((b - a) / 60_000).toInt() else 0
    }

    private val dayNames = listOf("أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")

    fun stats(addr: String): Stats = statsOf(sessions(addr))

    fun statsAll(addrs: Collection<String>): Stats = statsOf(addrs.flatMap { sessions(it) })

    private fun statsOf(list: List<Session>): Stats {
        val days = (6 downTo 0).map { off -> list.sumOf { overlapMin(it, dayStart(off), dayStart(off - 1)) } }
        val labels = (6 downTo 0).map { off ->
            if (off == 0) "اليوم" else {
                val c = Calendar.getInstance().apply { timeInMillis = dayStart(off) }
                dayNames[c.get(Calendar.DAY_OF_WEEK) - 1]
            }
        }
        val hours = IntArray(24)
        val since = dayStart(29)
        for (s in list) {
            if (s.end < since) continue
            var t = maxOf(s.start, since)
            while (t < s.end) {
                val c = Calendar.getInstance().apply { timeInMillis = t }
                val h = c.get(Calendar.HOUR_OF_DAY)
                c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
                val next = c.timeInMillis + 3_600_000L
                hours[h] += ((minOf(next, s.end) - t) / 60_000).toInt()
                t = next
            }
        }
        val total = list.sumOf { it.minutes }
        val peak = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 }
        return Stats(
            todayMin = days.last(),
            weekMin = days.sum(),
            totalMin = total,
            count = list.size,
            avgMin = if (list.isEmpty()) 0 else total / list.size,
            longestMin = list.maxOfOrNull { it.minutes } ?: 0,
            days = days,
            dayLabels = labels,
            hours = hours.toList(),
            peakHour = peak,
            recent = list.sortedByDescending { it.start }.take(10),
        )
    }
}

fun hourLabel(h: Int): String = when {
    h == 0 -> "12 بالليل"
    h < 12 -> "$h الصبح"
    h == 12 -> "12 الظهر"
    h < 17 -> "${h - 12} العصر"
    else -> "${h - 12} بالليل"
}

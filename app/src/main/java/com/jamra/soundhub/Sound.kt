package com.jamra.soundhub

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** إعدادات الصوت الخاصة بجهاز واحد. */
data class SoundProfile(
    val enabled: Boolean = true,
    val bands: List<Int> = emptyList(), // ملي بيل لكل نطاق (100 = 1 ديسيبل)
    val bass: Int = 0,                  // 0..1000
    val loudness: Int = 0,              // ملي بيل 0..1500
    val virtualizer: Int = 0,           // 0..1000
    val volume: Int = -1,               // 0..100 أو -1 = لا تلمس الصوت
    val preset: String = Presets.FLAT,
) {
    fun normalized(n: Int): SoundProfile =
        if (bands.size == n) this else copy(bands = List(n) { bands.getOrElse(it) { 0 } })

    fun toJson(): String = JSONObject()
        .put("enabled", enabled).put("bands", JSONArray(bands)).put("bass", bass)
        .put("loudness", loudness).put("virtualizer", virtualizer).put("volume", volume)
        .put("preset", preset).toString()

    companion object {
        fun fromJson(s: String): SoundProfile? = try {
            val o = JSONObject(s)
            val arr = o.optJSONArray("bands") ?: JSONArray()
            SoundProfile(
                enabled = o.optBoolean("enabled", true),
                bands = List(arr.length()) { arr.optInt(it) },
                bass = o.optInt("bass"),
                loudness = o.optInt("loudness"),
                virtualizer = o.optInt("virtualizer"),
                volume = o.optInt("volume", -1),
                preset = o.optString("preset", Presets.FLAT),
            )
        } catch (_: Throwable) {
            null
        }
    }
}

/** تخزين بروفايلات الصوت والأسماء المستعارة وسجل الاتصال لكل جهاز. */
object Profiles {
    private lateinit var prefs: SharedPreferences
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun init(c: Context) {
        prefs = c.getSharedPreferences("profiles", Context.MODE_PRIVATE)
    }

    fun has(addr: String) = prefs.contains("p_$addr")
    fun getOrNull(addr: String): SoundProfile? = prefs.getString("p_$addr", null)?.let { SoundProfile.fromJson(it) }
    fun get(addr: String): SoundProfile = getOrNull(addr) ?: SoundProfile()

    fun save(addr: String, p: SoundProfile) {
        prefs.edit().putString("p_$addr", p.toJson()).apply()
        _version.value++
    }

    fun delete(addr: String) {
        prefs.edit().remove("p_$addr").apply()
        _version.value++
    }

    fun nickname(addr: String): String? = prefs.getString("n_$addr", null)?.takeIf { it.isNotBlank() }
    fun setNickname(addr: String, n: String) {
        prefs.edit().putString("n_$addr", n.trim()).apply()
        _version.value++
    }

    fun displayName(d: DevInfo) = nickname(d.address) ?: d.name

    fun lastConnected(addr: String): Long = if (::prefs.isInitialized) prefs.getLong("t_$addr", 0) else 0
    fun connectCount(addr: String): Int = prefs.getInt("c_$addr", 0)
    fun markConnected(addr: String) {
        prefs.edit().putLong("t_$addr", System.currentTimeMillis()).putInt("c_$addr", connectCount(addr) + 1).apply()
    }
}

object Presets {
    const val FLAT = "مسطّح"
    const val CUSTOM = "مخصص"
    val names = listOf(FLAT, "بيز قوي", "بيز خفيف", "أصوات وغناء", "حدّة", "روك", "بوب", "قرآن وبودكاست")

    private fun gainDb(name: String, f: Int): Double = when (name) {
        "بيز قوي" -> when { f < 100 -> 7.0; f < 300 -> 5.0; f < 1000 -> 1.0; else -> 0.0 }
        "بيز خفيف" -> when { f < 100 -> 3.5; f < 300 -> 2.0; else -> 0.0 }
        "أصوات وغناء" -> when { f < 200 -> -2.0; f < 800 -> 1.0; f < 5000 -> 4.0; else -> 1.0 }
        "حدّة" -> when { f < 1000 -> 0.0; f < 5000 -> 3.0; else -> 6.0 }
        "روك" -> when { f < 150 -> 5.0; f < 600 -> 2.0; f < 2500 -> -1.0; f < 8000 -> 3.0; else -> 4.0 }
        "بوب" -> when { f < 150 -> -1.0; f < 600 -> 2.0; f < 4000 -> 4.0; else -> 1.0 }
        "قرآن وبودكاست" -> when { f < 120 -> -3.0; f < 500 -> 0.0; f < 4000 -> 4.0; else -> 1.0 }
        else -> 0.0
    }

    private fun bassFor(name: String) = when (name) {
        "بيز قوي" -> 650
        "بيز خفيف" -> 300
        "روك" -> 250
        else -> 0
    }

    fun apply(name: String, p: SoundProfile, info: SoundEngine.EqInfo): SoundProfile = p.copy(
        preset = name,
        bands = info.freqs.map { (gainDb(name, it) * 100).toInt().coerceIn(info.min, info.max) },
        bass = bassFor(name),
    )
}

/** محرك الصوت: معادل + بيز + رفع صوت + صوت محيطي، بيتطبق على كل الصوت الطالع من الجوال. */
object SoundEngine {
    data class EqInfo(val bands: Int, val freqs: List<Int>, val min: Int, val max: Int, val ok: Boolean)

    val eqInfo: EqInfo by lazy {
        try {
            val e = Equalizer(0, 0)
            val n = e.numberOfBands.toInt()
            val r = e.bandLevelRange
            val freqs = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 }
            e.release()
            EqInfo(n, freqs, r[0].toInt(), r[1].toInt(), true)
        } catch (_: Throwable) {
            EqInfo(5, listOf(60, 230, 910, 3600, 14000), -1500, 1500, false)
        }
    }

    private class Fx(session: Int) {
        val eq: Equalizer? = runCatching { Equalizer(1000, session) }.getOrNull()
        val bass: BassBoost? = runCatching { BassBoost(1000, session) }.getOrNull()
        val loud: LoudnessEnhancer? = runCatching { LoudnessEnhancer(session) }.getOrNull()
        val virt: Virtualizer? = runCatching { Virtualizer(1000, session) }.getOrNull()

        fun apply(p: SoundProfile?) {
            val on = p != null && p.enabled
            runCatching {
                eq?.let { e ->
                    if (on) p!!.bands.forEachIndexed { i, lvl ->
                        if (i < e.numberOfBands) e.setBandLevel(i.toShort(), lvl.toShort())
                    }
                    e.enabled = on
                }
            }
            runCatching {
                bass?.let { b ->
                    if (on && b.strengthSupported) b.setStrength(p!!.bass.toShort())
                    b.enabled = on && p!!.bass > 0
                }
            }
            runCatching {
                loud?.let { l ->
                    if (on) l.setTargetGain(p!!.loudness)
                    l.enabled = on && p!!.loudness > 0
                }
            }
            runCatching {
                virt?.let { v ->
                    if (on && v.strengthSupported) v.setStrength(p!!.virtualizer.toShort())
                    v.enabled = on && p!!.virtualizer > 0
                }
            }
        }

        fun release() {
            listOf(eq, bass, loud, virt).forEach { runCatching { it?.release() } }
        }
    }

    private val fx = mutableMapOf<Int, Fx>()
    private var current: SoundProfile? = null

    /** فاضي إذا كل إشي تمام، أو رسالة تحذير. */
    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    fun start() = attach(0)

    fun attach(session: Int) {
        if (fx.containsKey(session)) return
        fx[session] = Fx(session).also { it.apply(current) }
        updateStatus()
    }

    fun detach(session: Int) {
        if (session == 0) return
        fx.remove(session)?.release()
    }

    fun apply(p: SoundProfile?) {
        current = p
        fx.values.forEach { it.apply(p) }
        updateStatus()
    }

    fun stop() {
        fx.values.forEach { it.release() }
        fx.clear()
    }

    private fun updateStatus() {
        val global = fx[0]
        _status.value = when {
            fx.isEmpty() -> ""
            global?.eq == null && fx.size == 1 ->
                "جوالك ما سمح بالمعادل العام. التعديلات رح تشتغل مع تطبيقات الموسيقى اللي بتدعم المعادل (زي Spotify وYouTube Music) لما تشغّل فيها إشي."
            else -> ""
        }
    }
}

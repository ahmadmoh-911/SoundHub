package com.soundhub.app

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ln
import kotlin.math.roundToInt

/** إعدادات الصوت الخاصة بجهاز واحد. */
data class SoundProfile(
    val enabled: Boolean = true,
    val gains: List<Float> = List(Eq.BANDS) { 0f }, // ديسيبل لكل نطاق (-12..+12)
    val clearBass: Int = 0,                         // -10..+10 (زي Clear Bass بسوني)
    val preamp: Float = 0f,                         // ديسيبل (-12..+6)
    val antiClip: Boolean = true,                   // منع التشويش التلقائي
    val virtualizer: Int = 0,                       // 0..100
    val volume: Int = -1,                           // 0..100 أو -1 = لا تلمس الصوت
    val preset: String = Presets.FLAT,
) {
    fun normalized(): SoundProfile =
        if (gains.size == Eq.BANDS) this else copy(gains = List(Eq.BANDS) { gains.getOrElse(it) { 0f } })

    /** الكسب الفعلي لكل نطاق بعد إضافة الـ Clear Bass. */
    fun effectiveGains(): List<Float> = gains.mapIndexed { i, g ->
        (g + clearBass * 0.9f * Eq.bassWeight[i]).coerceIn(-15f, 15f)
    }

    /** الـ Preamp الفعلي: بيخفض الصوت شوي قبل المعادل لما في رفع كبير، عشان ما يصير تكسير. */
    fun effectivePreamp(): Float {
        val maxBoost = effectiveGains().maxOrNull()?.coerceAtLeast(0f) ?: 0f
        return preamp - if (antiClip) maxBoost * 0.6f else 0f
    }

    fun toJson(): String = JSONObject()
        .put("v", 2).put("enabled", enabled).put("gains", JSONArray(gains.map { it.toDouble() }))
        .put("clearBass", clearBass).put("preamp", preamp.toDouble()).put("antiClip", antiClip)
        .put("virtualizer", virtualizer).put("volume", volume).put("preset", preset).toString()

    companion object {
        fun fromJson(s: String): SoundProfile? = try {
            val o = JSONObject(s)
            if (o.optInt("v") < 2) null else {
                val arr = o.optJSONArray("gains") ?: JSONArray()
                SoundProfile(
                    enabled = o.optBoolean("enabled", true),
                    gains = List(arr.length()) { arr.optDouble(it, 0.0).toFloat() },
                    clearBass = o.optInt("clearBass"),
                    preamp = o.optDouble("preamp", 0.0).toFloat(),
                    antiClip = o.optBoolean("antiClip", true),
                    virtualizer = o.optInt("virtualizer"),
                    volume = o.optInt("volume", -1),
                    preset = o.optString("preset", Presets.FLAT),
                ).normalized()
            }
        } catch (_: Throwable) {
            null
        }
    }
}

/** نطاقات المعادل: 10 نطاقات قياسية (زي المعادلات الاحترافية). */
object Eq {
    const val BANDS = 10
    const val MIN_DB = -12f
    const val MAX_DB = 12f
    val freqs = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    val labels = listOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")
    // الحد العلوي لكل نطاق (منتصف لوغاريتمي بين النطاق والي بعده)
    val cutoffs = listOf(44f, 88f, 177f, 354f, 707f, 1414f, 2828f, 5657f, 11314f, 20000f)
    // تأثير الـ Clear Bass على كل نطاق
    val bassWeight = listOf(1f, 0.85f, 0.5f, 0.15f, 0f, 0f, 0f, 0f, 0f, 0f)
}

/** تخزين بروفايلات الصوت والأسماء المستعارة وسجل الاتصال لكل جهاز. */
object Profiles {
    private lateinit var prefs: SharedPreferences
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun init(c: Context) {
        prefs = c.getSharedPreferences("profiles", Context.MODE_PRIVATE)
    }

    fun has(addr: String) = getOrNull(addr) != null
    fun getOrNull(addr: String): SoundProfile? = prefs.getString("p_$addr", null)?.let { SoundProfile.fromJson(it) }
    fun get(addr: String): SoundProfile = getOrNull(addr) ?: SoundProfile()

    fun save(addr: String, p: SoundProfile) {
        prefs.edit().putString("p_$addr", p.toJson()).apply()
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

    private val table: LinkedHashMap<String, List<Float>> = linkedMapOf(
        FLAT to List(10) { 0f },
        "بيز قوي" to listOf(6f, 5.5f, 4.5f, 2.5f, 0.5f, 0f, 0f, 0f, 0.5f, 1f),
        "حماسي" to listOf(4f, 3.5f, 2f, 0f, -1f, 0f, 1.5f, 3f, 3.5f, 3f),
        "ساطع" to listOf(0f, 0f, 0f, 0f, 0f, 1f, 2.5f, 4f, 4.5f, 4f),
        "أصوات وغناء" to listOf(-2f, -2f, -1f, 0f, 2f, 3.5f, 4f, 3f, 1f, 0f),
        "قرآن وبودكاست" to listOf(-4f, -3f, -1f, 0f, 1.5f, 3f, 4f, 3f, 1f, -1f),
        "ناعم" to listOf(2f, 2f, 1.5f, 1f, 0f, -1f, -2f, -3f, -4f, -5f),
        "مريح" to listOf(-1f, 0f, 1f, 1f, 0f, -1f, -1f, -2f, -2f, -2f),
        "حاد" to listOf(0f, 0f, 0f, 0f, 0f, 0.5f, 2f, 4f, 5f, 6f),
        "سينما" to listOf(4f, 3f, 1f, 0f, -1f, 0f, 1f, 2f, 3f, 3f),
    )
    val names: List<String> get() = table.keys.toList()

    fun apply(name: String, p: SoundProfile): SoundProfile =
        p.copy(preset = name, gains = table[name] ?: p.gains, clearBass = 0)
}

/**
 * محرك الصوت.
 * - الأساسي: DynamicsProcessing (أندرويد 9+) — 10 نطاقات دقيقة + Preamp + Limiter بيمنع التكسير.
 * - الاحتياطي: المعادل القديم (لو الجوال ما سمح بالأول).
 */
object SoundEngine {
    private class Fx(session: Int) {
        val dp: DynamicsProcessing? = runCatching {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                false, 0,
                false, 0,
                true, Eq.BANDS,
                true,
            ).build()
            DynamicsProcessing(1000, session, cfg)
        }.getOrNull()
        val legacy: Equalizer? = if (dp == null) runCatching { Equalizer(1000, session) }.getOrNull() else null
        val virt: Virtualizer? = runCatching { Virtualizer(1000, session) }.getOrNull()

        fun apply(p: SoundProfile?) {
            val on = p != null && p.enabled
            dp?.let { d ->
                runCatching {
                    if (on) {
                        val g = p!!.effectiveGains()
                        d.setPostEqAllChannelsTo(DynamicsProcessing.Eq(true, true, Eq.BANDS))
                        for (i in 0 until Eq.BANDS) {
                            d.setPostEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, Eq.cutoffs[i], g[i]))
                        }
                        d.setInputGainAllChannelsTo(p.effectivePreamp())
                        d.setLimiterAllChannelsTo(
                            DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f),
                        )
                    }
                    d.enabled = on
                }
            }
            legacy?.let { e ->
                runCatching {
                    if (on) {
                        val g = p!!.effectiveGains()
                        val n = e.numberOfBands.toInt()
                        val range = e.bandLevelRange
                        for (b in 0 until n) {
                            val hz = e.getCenterFreq(b.toShort()) / 1000
                            val db = interp(g, hz) + p.effectivePreamp().coerceAtMost(0f) * 0.5f
                            val mb = (db * 100).roundToInt().coerceIn(range[0].toInt(), range[1].toInt())
                            e.setBandLevel(b.toShort(), mb.toShort())
                        }
                    }
                    e.enabled = on
                }
            }
            virt?.let { v ->
                runCatching {
                    if (on && v.strengthSupported) v.setStrength((p!!.virtualizer * 10).toShort())
                    v.enabled = on && p!!.virtualizer > 0
                }
            }
        }

        /** قيمة المعادل عند تردد معيّن (تقريب لوغاريتمي بين النطاقات العشرة). */
        private fun interp(g: List<Float>, hz: Int): Float {
            val f = Eq.freqs
            if (hz <= f.first()) return g.first()
            if (hz >= f.last()) return g.last()
            val i = f.indexOfLast { it <= hz }
            val t = ((ln(hz.toDouble()) - ln(f[i].toDouble())) / (ln(f[i + 1].toDouble()) - ln(f[i].toDouble()))).toFloat()
            return g[i] + (g[i + 1] - g[i]) * t
        }

        val works: Boolean get() = dp != null || legacy != null

        fun release() {
            listOf(dp, legacy, virt).forEach { runCatching { it?.release() } }
        }
    }

    private val fx = mutableMapOf<Int, Fx>()
    private var current: SoundProfile? = null

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    /** "احترافي" إذا شغال DynamicsProcessing، "أساسي" إذا المعادل القديم. */
    private val _engineName = MutableStateFlow("")
    val engineName: StateFlow<String> = _engineName.asStateFlow()

    fun start() = attach(0)

    fun attach(session: Int) {
        if (fx.containsKey(session)) return
        fx[session] = Fx(session).also { it.apply(current) }
        updateStatus()
    }

    fun detach(session: Int) {
        if (session == 0) return
        fx.remove(session)?.release()
        updateStatus()
    }

    fun apply(p: SoundProfile?) {
        current = p
        fx.values.forEach { it.apply(p) }
    }

    fun stop() {
        fx.values.forEach { it.release() }
        fx.clear()
        updateStatus()
    }

    private fun updateStatus() {
        val global = fx[0]
        _engineName.value = when {
            fx.values.any { it.dp != null } -> "المحرك الاحترافي (10 نطاقات + منع التشويش)"
            fx.values.any { it.legacy != null } -> "المحرك الأساسي"
            else -> ""
        }
        _status.value = if (fx.isNotEmpty() && global?.works != true && fx.size == 1)
            "جوالك ما سمح بالمعادل العام. التعديلات رح تشتغل مع تطبيقات الموسيقى اللي بتدعم المعادل (زي Spotify وYouTube Music)."
        else ""
    }
}

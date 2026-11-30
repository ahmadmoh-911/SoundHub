package com.jamra.soundhub

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice

/** كل المعلومات اللي بنعرفها عن جهاز بلوتوث. */
data class DevInfo(
    val address: String,
    val name: String,
    val bonded: Boolean = false,
    val connected: Boolean = false,
    val majorClass: Int? = null,
    val deviceClass: Int? = null,
    val tech: Int = BluetoothDevice.DEVICE_TYPE_UNKNOWN,
    val battery: Int? = null,
    val rssi: Int? = null,
    val uuids: List<String> = emptyList(),
    val manufacturerId: Int? = null,
    val lastSeen: Long = System.currentTimeMillis(),
    val gatt: Map<String, String> = emptyMap(),
) {
    val kind: Kind get() = Kinds.detect(this)
    val brand: String? get() = Brands.detect(this)
    val isAudio: Boolean
        get() = kind == Kind.HEADPHONES || kind == Kind.SPEAKER || kind == Kind.CAR ||
            uuids.any { it == "110B" || it == "111E" || it == "1108" }
    val hasLe: Boolean
        get() = tech == BluetoothDevice.DEVICE_TYPE_LE || tech == BluetoothDevice.DEVICE_TYPE_DUAL
}

enum class Kind(val label: String, val emoji: String) {
    HEADPHONES("سماعة أذن", "🎧"),
    SPEAKER("سبيكر", "🔊"),
    WATCH("ساعة / سوار", "⌚"),
    PHONE("جوال", "📱"),
    COMPUTER("كمبيوتر", "💻"),
    CAR("سيارة", "🚗"),
    INPUT("كيبورد / ماوس / يد تحكم", "🎮"),
    TV("تلفزيون / شاشة", "📺"),
    HEALTH("جهاز صحي", "❤️"),
    OTHER("جهاز بلوتوث", "🔵"),
}

object Kinds {
    fun detect(d: DevInfo): Kind {
        // 1) من كود الجهاز اللي بيبعته (الأدق)
        when (d.deviceClass) {
            BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES,
            BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
            BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> return Kind.HEADPHONES
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
            BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
            BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> return nameKind(d.name) ?: Kind.SPEAKER
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> return Kind.CAR
            BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER,
            BluetoothClass.Device.AUDIO_VIDEO_VIDEO_MONITOR -> return Kind.TV
            BluetoothClass.Device.WEARABLE_WRIST_WATCH -> return Kind.WATCH
        }
        // 2) من الاسم
        nameKind(d.name)?.let { return it }
        // 3) من الخدمات اللي بيدعمها
        if ("180D" in d.uuids || "FEE0" in d.uuids || "FEE1" in d.uuids) return Kind.WATCH
        if ("110B" in d.uuids || "111E" in d.uuids || "1108" in d.uuids) return Kind.HEADPHONES
        if ("1124" in d.uuids || "1812" in d.uuids) return Kind.INPUT
        // 4) من الفئة العامة
        return when (d.majorClass) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> Kind.HEADPHONES
            BluetoothClass.Device.Major.PHONE -> Kind.PHONE
            BluetoothClass.Device.Major.COMPUTER -> Kind.COMPUTER
            BluetoothClass.Device.Major.WEARABLE -> Kind.WATCH
            BluetoothClass.Device.Major.PERIPHERAL -> Kind.INPUT
            BluetoothClass.Device.Major.HEALTH -> Kind.HEALTH
            else -> Kind.OTHER
        }
    }

    private fun nameKind(raw: String): Kind? {
        val n = raw.lowercase()
        return when {
            listOf("band", "watch", "amazfit", "gts", "gtr", "fit ", "huawei fit").any { it in n } -> Kind.WATCH
            listOf("buds", "airdots", "earphone", "earbud", "pods", "headphone", "headset", "wh-", "wf-", "wi-",
                "tws", "freebuds", "enco", "earfun", "soundpeats", "liberty", "redmi buds", "ep ", "ebs").any { it in n } -> Kind.HEADPHONES
            listOf("keyboard", "mouse", "controller", "gamepad", "dualsense", "xbox").any { it in n } -> Kind.INPUT
            listOf("srs-", "speaker", "boom", "flip", "charge", "clip", "soundlink", "soundcore", "partybox").any { it in n } -> Kind.SPEAKER
            listOf("carkit", "car audio", "car kit", "my car", "audi", "bmw", "toyota", "hyundai", "mazda").any { it in n } -> Kind.CAR
            listOf(" tv", "tv ", "bravia", "smart tv").any { it in " $n " } -> Kind.TV
            else -> null
        }
    }
}

object Brands {
    // أشهر الشركات حسب أرقام الشركات الرسمية بالبلوتوث (Bluetooth SIG company IDs)
    private val companyIds = mapOf(
        0x004C to "Apple",
        0x0006 to "Microsoft",
        0x0075 to "Samsung",
        0x012D to "Sony",
        0x0157 to "Huami (Amazfit / Mi Band)",
        0x038F to "Xiaomi شاومي",
        0x00E0 to "Google",
        0x027D to "Huawei",
        0x0087 to "Garmin",
        0x009E to "Bose",
        0x0057 to "Harman (JBL)",
        0x0171 to "Amazon",
    )

    private val nameHints = listOf(
        "redmi" to "Xiaomi شاومي (Redmi)",
        "poco" to "Xiaomi شاومي (POCO)",
        "xiaomi" to "Xiaomi شاومي",
        "airdots" to "Xiaomi شاومي",
        "mi smart band" to "Xiaomi شاومي",
        "mi band" to "Xiaomi شاومي",
        "mi true wireless" to "Xiaomi شاومي",
        "amazfit" to "Amazfit (Zepp)",
        "sony" to "Sony سوني",
        "srs-" to "Sony سوني",
        "wh-" to "Sony سوني",
        "wf-" to "Sony سوني",
        "wi-" to "Sony سوني",
        "jbl" to "JBL",
        "galaxy" to "Samsung سامسونج",
        "samsung" to "Samsung سامسونج",
        "airpods" to "Apple",
        "beats" to "Apple (Beats)",
        "freebuds" to "Huawei هواوي",
        "huawei" to "Huawei هواوي",
        "honor" to "Honor",
        "oppo" to "OPPO",
        "enco" to "OPPO",
        "realme" to "realme",
        "oneplus" to "OnePlus",
        "nothing" to "Nothing",
        "soundcore" to "Anker (Soundcore)",
        "anker" to "Anker",
        "qcy" to "QCY",
        "lenovo" to "Lenovo",
        "thinkplus" to "Lenovo",
        "baseus" to "Baseus",
        "haylou" to "Haylou",
        "bose" to "Bose",
        "sennheiser" to "Sennheiser",
        "marshall" to "Marshall",
        "jabra" to "Jabra",
        "edifier" to "Edifier",
        "pixel buds" to "Google",
        "logitech" to "Logitech",
        "philips" to "Philips",
        "oraimo" to "Oraimo",
        "awei" to "Awei",
        "joyroom" to "Joyroom",
        "tecno" to "Tecno",
        "infinix" to "Infinix",
        "lg-" to "LG",
        "dualsense" to "Sony سوني",
        "xbox" to "Microsoft",
    )

    fun detect(d: DevInfo): String? {
        val n = d.name.lowercase()
        if (n.startsWith("mi ") || n.startsWith("mi-")) return "Xiaomi شاومي"
        nameHints.firstOrNull { it.first in n }?.let { return it.second }
        d.gatt["الشركة المصنّعة"]?.takeIf { it.isNotBlank() }?.let { return it }
        d.manufacturerId?.let { companyIds[it] }?.let { return it }
        return null
    }
}

object Services {
    private val labels = mapOf(
        "110B" to "تشغيل صوت ستيريو (A2DP)",
        "110A" to "مصدر صوت (A2DP)",
        "110E" to "التحكم بالتشغيل (AVRCP)",
        "110C" to "التحكم بالتشغيل (AVRCP)",
        "110F" to "التحكم بالتشغيل (AVRCP)",
        "111E" to "المكالمات (HFP)",
        "1108" to "سماعة رأس (HSP)",
        "111F" to "بوابة مكالمات",
        "1112" to "بوابة سماعة رأس",
        "1101" to "منفذ تسلسلي (SPP)",
        "1124" to "أجهزة إدخال (HID)",
        "1812" to "أجهزة إدخال (HOGP)",
        "1115" to "مشاركة نت (PAN)",
        "1116" to "مشاركة نت (NAP)",
        "112F" to "دفتر الأسماء (PBAP)",
        "1132" to "الرسائل (MAP)",
        "1105" to "نقل ملفات (OPP)",
        "1106" to "نقل ملفات (FTP)",
        "1200" to "تعريف الجهاز (PnP)",
        "180F" to "قراءة البطارية",
        "180D" to "نبض القلب",
        "180A" to "معلومات الجهاز",
        "1800" to "الخدمة العامة (GAP)",
        "184E" to "LE Audio",
        "1850" to "LE Audio",
        "FE2C" to "Google Fast Pair",
        "FEE0" to "خدمة Huami / شاومي",
        "FEE1" to "خدمة Huami / شاومي",
        "FE95" to "خدمة شاومي",
    )

    fun label(uuid: String): String = labels[uuid] ?: if (uuid.length == 4) "خدمة 0x$uuid" else "خدمة خاصة بالشركة"

    fun labelsOf(d: DevInfo): List<String> = d.uuids.map { label(it) }.distinct()
}

/** بيحوّل UUID طويل لشكل قصير (مثلاً 110B) إذا كان من الخدمات القياسية. */
fun shortUuid(s: String): String {
    val l = s.lowercase()
    return if (l.startsWith("0000") && l.endsWith("-0000-1000-8000-00805f9b34fb")) l.substring(4, 8).uppercase() else l
}

fun techLabel(t: Int): String = when (t) {
    BluetoothDevice.DEVICE_TYPE_CLASSIC -> "كلاسيك (Classic)"
    BluetoothDevice.DEVICE_TYPE_LE -> "منخفض الطاقة (BLE)"
    BluetoothDevice.DEVICE_TYPE_DUAL -> "مزدوج (Classic + BLE)"
    else -> "غير معروف"
}

fun rssiLabel(r: Int): String = when {
    r >= -60 -> "ممتازة ($r dBm)"
    r >= -75 -> "جيدة ($r dBm)"
    r >= -90 -> "ضعيفة ($r dBm)"
    else -> "ضعيفة جداً ($r dBm)"
}

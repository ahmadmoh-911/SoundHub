package com.soundhub.app

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import org.json.JSONArray

/** بيفتح شاشات التطبيق الحقيقية ببيانات تجريبية، لتصويرها بس. */
class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val buds = "00:00:00:00:00:01"
        val spk = "00:00:00:00:00:02"
        val band = "00:00:00:00:00:03"
        val audio = listOf("110B", "110E", "111E")
        Profiles.save(buds, SoundProfile(gains = listOf(4f, 3.5f, 2f, 0f, -1f, 0f, 1.5f, 3f, 3.5f, 3f), clearBass = 3, preset = "حماسي", volume = 60))
        Profiles.save(spk, SoundProfile(gains = listOf(6f, 5.5f, 4.5f, 2.5f, 0.5f, 0f, 0f, 0f, 0.5f, 1f), clearBass = 5, preset = "بيز قوي", volume = 75))
        val now = System.currentTimeMillis()
        val e = getSharedPreferences("usage", Context.MODE_PRIVATE).edit()
        for ((addr, mins) in mapOf(buds to listOf(48, 95, 62, 120, 35, 88, 74), spk to listOf(30, 0, 55, 80, 20, 0, 42))) {
            val arr = JSONArray()
            mins.forEachIndexed { i, m ->
                if (m > 0) {
                    val end = now - (6 - i) * 86_400_000L - (i % 3) * 3_600_000L - 600_000L
                    arr.put(JSONArray().put(end - m * 60_000L).put(end))
                }
            }
            e.putString("s_$addr", arr.toString())
        }
        e.commit()
        Bt.demo(
            listOf(
                DevInfo(buds, "Mi True Wireless Earphones 2 Basic", bonded = true, connected = true, majorClass = BluetoothClass.Device.Major.AUDIO_VIDEO,
                    deviceClass = BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET, tech = BluetoothDevice.DEVICE_TYPE_DUAL, battery = 80, uuids = audio),
                DevInfo(spk, "SRS-XB10", bonded = true, majorClass = BluetoothClass.Device.Major.AUDIO_VIDEO,
                    deviceClass = BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, tech = BluetoothDevice.DEVICE_TYPE_CLASSIC, uuids = audio),
                DevInfo(band, "Mi Smart Band 6", bonded = true, connected = true, tech = BluetoothDevice.DEVICE_TYPE_LE, battery = 64, uuids = listOf("180D", "FEE0")),
            ), buds, emptyMap(),
        )
        val screen = intent.getStringExtra("screen") ?: "home"
        setContent {
            AppTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize(), color = C.bg) {
                        when (screen) {
                            "sound" -> DeviceScreen(buds, 1, onBack = {})
                            "usage" -> DeviceScreen(buds, 2, onBack = {})
                            "status" -> DeviceScreen(buds, 0, onBack = {})
                            "stats" -> StatsScreen(onBack = {}, onOpen = {})
                            else -> HomeScreen(go = { _, _ -> }, onScan = {}, onStats = {})
                        }
                    }
                }
            }
        }
    }
}

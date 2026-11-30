package com.soundhub.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** خدمة بالخلفية: لما تتصل سماعة أو سبيكر، بتطبّق البروفايل تبعه لحالها. */
class SoundService : Service() {
    companion object {
        private const val CH = "sound"
        private const val ID = 7
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var registered = false
    private var lastVolumeFor: String? = null

    // تطبيقات الموسيقى (Spotify، YouTube Music...) بتبلّغ عن جلسات الصوت تبعتها عشان المعادل يشتغل عليها
    private val sessions = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val s = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
            if (s <= 0) return
            when (i.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> SoundEngine.attach(s)
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> SoundEngine.detach(s)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "مركز الصوت", NotificationManager.IMPORTANCE_LOW))
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ID, notif("جاهز"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(ID, notif("جاهز"))
            }
        } catch (_: Throwable) {
            stopSelf()
            return
        }
        ContextCompat.registerReceiver(
            this, sessions,
            IntentFilter().apply {
                addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        registered = true
        SoundEngine.start()

        // كل ما تتغير السماعة الشغالة أو ينحفظ بروفايل → طبّق
        scope.launch {
            combine(Bt.activeAudio, Profiles.version) { a, _ -> a }.collect { applyFor(it) }
        }
        // مراقبة بطارية كل فردة لما تكون سماعة أذن متصلة
        scope.launch {
            Bt.devices.collect { m ->
                Bt.setBudsWatch(m.values.any { it.connected && it.kind == Kind.HEADPHONES })
            }
        }
        // كل دقيقة: نبضة للجلسات المفتوحة + عيّنة بطارية
        scope.launch {
            while (true) {
                delay(60_000)
                Bt.refresh()
                Usage.heartbeat(Bt.devices.value.values.filter { it.connected }.map { it.address })
            }
        }
        // مستوى الصوت التلقائي — مرة وحدة عند الاتصال
        scope.launch {
            Bt.activeAudio.collect { addr ->
                if (addr == null) {
                    lastVolumeFor = null
                } else if (addr != lastVolumeFor) {
                    lastVolumeFor = addr
                    val p = Profiles.getOrNull(addr)
                    if (p != null && p.enabled && p.volume >= 0) {
                        delay(1500)
                        setVolume(p.volume)
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Bt.refresh()
        return START_STICKY
    }

    private fun applyFor(addr: String?) {
        val p = addr?.let { Profiles.getOrNull(it) }
        SoundEngine.apply(p)
        val name = addr?.let { a -> Bt.devices.value[a]?.let { Profiles.displayName(it) } ?: a }
        val text = when {
            addr == null -> "ما في سماعة أو سبيكر متصل"
            p == null -> "$name · بدون بروفايل"
            !p.enabled -> "$name · البروفايل متوقف"
            else -> "$name · ${p.preset}"
        }
        getSystemService(NotificationManager::class.java).notify(ID, notif(text))
    }

    private fun setVolume(pct: Int) {
        val am = getSystemService(AudioManager::class.java) ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * pct / 100f).roundToInt(), 0) }
    }

    private fun notif(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("مركز الصوت")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        Bt.setBudsWatch(false)
        if (registered) runCatching { unregisterReceiver(sessions) }
        SoundEngine.stop()
        super.onDestroy()
    }
}

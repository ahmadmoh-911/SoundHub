package com.soundhub.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.os.ParcelUuid
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** كل التعامل مع البلوتوث: الأجهزة المقترنة، البحث، الاتصال، البطارية، وقراءة معلومات BLE. */
@SuppressLint("MissingPermission")
object Bt {
    private const val ACTION_BATTERY = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
    private const val EXTRA_BATTERY = "android.bluetooth.device.extra.BATTERY_LEVEL"

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())

    private val _devices = MutableStateFlow<Map<String, DevInfo>>(emptyMap())
    val devices: StateFlow<Map<String, DevInfo>> = _devices.asStateFlow()

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    /** عنوان السماعة/السبيكر اللي الصوت طالع عليه هلأ. */
    private val _activeAudio = MutableStateFlow<String?>(null)
    val activeAudio: StateFlow<String?> = _activeAudio.asStateFlow()

    /** شحن كل فردة والعلبة، مربوط بعنوان السماعة الكلاسيكي. */
    private val _buds = MutableStateFlow<Map<String, BudsBattery>>(emptyMap())
    val buds: StateFlow<Map<String, BudsBattery>> = _buds.asStateFlow()

    /** مختبر البطارية: الإعلانات الخام القريبة (عشان نضيف دعم سماعات جديدة). */
    data class Advert(val address: String, val name: String?, val rssi: Int, val data: String, val time: Long)
    private val _adverts = MutableStateFlow<Map<String, Advert>>(emptyMap())
    val adverts: StateFlow<Map<String, Advert>> = _adverts.asStateFlow()
    private val _capturing = MutableStateFlow(false)
    val capturing: StateFlow<Boolean> = _capturing.asStateFlow()

    private val FAST_PAIR = ParcelUuid.fromString("0000fe2c-0000-1000-8000-00805f9b34fb")

    private val aclConnected = mutableSetOf<String>()
    private var a2dp: BluetoothA2dp? = null
    private var headset: BluetoothHeadset? = null
    private var proxiesRequested = false

    val adapter: BluetoothAdapter?
        get() = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun init(ctx: Context) {
        app = ctx.applicationContext
        val f = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(ACTION_BATTERY)
        }
        ContextCompat.registerReceiver(app, receiver, f, ContextCompat.RECEIVER_EXPORTED)
        _enabled.value = adapter?.isEnabled == true
    }

    // ------------------------------------------------------------------ الصلاحيات
    fun neededPerms(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= 31) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    private fun granted(p: String) = ContextCompat.checkSelfPermission(app, p) == PackageManager.PERMISSION_GRANTED
    fun hasConnectPerm() = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)
    fun hasScanPerm() = if (Build.VERSION.SDK_INT >= 31) granted(Manifest.permission.BLUETOOTH_SCAN)
    else granted(Manifest.permission.ACCESS_FINE_LOCATION)
    fun hasAllPerms() = hasConnectPerm() && hasScanPerm()

    fun onPermissionsGranted() {
        val ad = adapter ?: return
        if (!proxiesRequested) {
            proxiesRequested = true
            try {
                ad.getProfileProxy(app, proxyListener, BluetoothProfile.A2DP)
                ad.getProfileProxy(app, proxyListener, BluetoothProfile.HEADSET)
            } catch (_: Throwable) {
                proxiesRequested = false
            }
        }
        refresh()
    }

    private val proxyListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dp = proxy as BluetoothA2dp
                BluetoothProfile.HEADSET -> headset = proxy as BluetoothHeadset
            }
            refresh()
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dp = null
                BluetoothProfile.HEADSET -> headset = null
            }
        }
    }

    // ------------------------------------------------------------------ قراءة الأجهزة
    private fun safeName(d: BluetoothDevice): String? = try {
        d.name?.takeIf { it.isNotBlank() }
    } catch (_: SecurityException) {
        null
    }

    /** نسبة البطارية — أندرويد ما بيعطيها رسمياً، فبنستخدم الدالة المخفية اللي بيستخدمها النظام نفسه. */
    private fun readBattery(d: BluetoothDevice): Int? = try {
        (d.javaClass.getMethod("getBatteryLevel").invoke(d) as Int).takeIf { it in 0..100 }
    } catch (_: Throwable) {
        null
    }

    private fun isConnected(d: BluetoothDevice): Boolean = try {
        d.javaClass.getMethod("isConnected").invoke(d) as Boolean
    } catch (_: Throwable) {
        false
    }

    private fun build(
        old: DevInfo?,
        d: BluetoothDevice,
        bonded: Boolean? = null,
        connected: Boolean? = null,
        rssi: Int? = null,
        mfr: Int? = null,
        advName: String? = null,
    ): DevInfo {
        val cls = try { d.bluetoothClass } catch (_: Throwable) { null }
        val uuids = try { d.uuids?.map { shortUuid(it.uuid.toString()) } } catch (_: Throwable) { null }
        val isConn = connected ?: old?.connected ?: false
        val bondedNow = bonded ?: try { d.bondState == BluetoothDevice.BOND_BONDED } catch (_: Throwable) { old?.bonded ?: false }
        return DevInfo(
            address = d.address,
            name = safeName(d) ?: advName?.takeIf { it.isNotBlank() } ?: old?.name ?: d.address,
            bonded = bondedNow,
            connected = isConn,
            majorClass = cls?.majorDeviceClass ?: old?.majorClass,
            deviceClass = cls?.deviceClass ?: old?.deviceClass,
            tech = try { d.type } catch (_: Throwable) { old?.tech ?: BluetoothDevice.DEVICE_TYPE_UNKNOWN },
            battery = readBattery(d) ?: if (isConn) old?.battery else null,
            rssi = rssi ?: old?.rssi,
            uuids = uuids?.takeIf { it.isNotEmpty() } ?: old?.uuids ?: emptyList(),
            manufacturerId = mfr ?: old?.manufacturerId,
            lastSeen = System.currentTimeMillis(),
            gatt = old?.gatt ?: emptyMap(),
        )
    }

    private fun put(d: DevInfo) = _devices.update { it + (d.address to d) }

    /** بس لتصوير الشاشات: أجهزة تجريبية بدل البلوتوث الحقيقي. */
    fun demo(list: List<DevInfo>, active: String, b: Map<String, BudsBattery>) {
        _enabled.value = true
        _devices.value = list.associateBy { it.address }
        _activeAudio.value = active
        _buds.value = b
    }

    fun refresh() {
        val ad = adapter ?: return
        _enabled.value = ad.isEnabled
        if (!hasConnectPerm() || !ad.isEnabled) return
        val bonded = try { ad.bondedDevices.orEmpty() } catch (_: Throwable) { emptySet() }
        val viaProfiles = try {
            (a2dp?.connectedDevices.orEmpty() + headset?.connectedDevices.orEmpty()).map { it.address }.toSet()
        } catch (_: Throwable) {
            emptySet()
        }
        val bondedAddrs = bonded.map { it.address }.toSet()
        _devices.update { old ->
            val m = old.toMutableMap()
            for ((k, v) in old) if (v.bonded && k !in bondedAddrs) m[k] = v.copy(bonded = false, connected = false)
            for (d in bonded) {
                val conn = isConnected(d) || d.address in aclConnected || d.address in viaProfiles
                m[d.address] = build(old[d.address], d, bonded = true, connected = conn)
            }
            m
        }
        for (d in _devices.value.values) {
            if (d.connected) {
                Usage.start(d.address)
                d.battery?.let { BatteryLog.add(d.address, it) }
            } else {
                Usage.end(d.address)
            }
        }
        updateActiveAudio()
    }

    private fun updateActiveAudio() {
        val viaA2dp: List<String> = (try { a2dp?.connectedDevices?.map { it.address } } catch (_: Throwable) { null }) ?: emptyList()
        val candidates = viaA2dp.ifEmpty {
            _devices.value.values.filter { it.connected && it.isAudio }.map { it.address }
        }
        _activeAudio.value = candidates.maxByOrNull { Profiles.lastConnected(it) }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val d = IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            when (i.action) {
                BluetoothDevice.ACTION_FOUND -> d?.let {
                    val r = i.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    put(build(_devices.value[it.address], it, rssi = r.takeIf { v -> v != Short.MIN_VALUE.toInt() }))
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> d?.let {
                    aclConnected += it.address
                    Profiles.markConnected(it.address)
                    Usage.start(it.address)
                    put(build(_devices.value[it.address], it, connected = true))
                    updateActiveAudio()
                    // الخدمات (UUIDs) والبطارية بتوصل بعد الاتصال بشوي
                    main.postDelayed({ refresh() }, 2500)
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> d?.let {
                    aclConnected -= it.address
                    Usage.end(it.address)
                    _buds.update { m -> m - it.address }
                    put(build(_devices.value[it.address], it, connected = false))
                    updateActiveAudio()
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> refresh()
                BluetoothDevice.ACTION_NAME_CHANGED -> d?.let { put(build(_devices.value[it.address], it)) }
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    _enabled.value = adapter?.isEnabled == true
                    if (!_enabled.value) {
                        aclConnected.forEach { a -> Usage.end(a) }
                        aclConnected.clear()
                        _buds.value = emptyMap()
                        _devices.update { m -> m.mapValues { it.value.copy(connected = false, battery = null) } }
                        _activeAudio.value = null
                    } else {
                        main.postDelayed({ refresh() }, 1500)
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> _scanning.value = true
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> main.postDelayed({ refresh() }, 600)
                ACTION_BATTERY -> d?.let {
                    val lvl = i.getIntExtra(EXTRA_BATTERY, -1)
                    if (lvl in 0..100) {
                        _devices.value[it.address]?.let { old -> put(old.copy(battery = lvl)) }
                        BatteryLog.add(it.address, lvl)
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ البحث عن أجهزة جديدة
    private val leCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, r: ScanResult) {
            val rec = r.scanRecord
            val m = rec?.manufacturerSpecificData
            val mfr = if (m != null && m.size() > 0) m.keyAt(0) else null
            put(build(_devices.value[r.device.address], r.device, rssi = r.rssi, mfr = mfr, advName = rec?.deviceName))
            handleAdvert(r)
        }
    }

    // ------------------------------------------------------------------ بطارية كل فردة (إعلانات BLE)
    private val budsCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, r: ScanResult) = handleAdvert(r)
        override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach { handleAdvert(it) }
    }
    private var budsWatching = false

    private fun handleAdvert(r: ScanResult) {
        val rec = r.scanRecord ?: return
        if (_capturing.value) {
            val parts = ArrayList<String>()
            rec.manufacturerSpecificData?.let { m ->
                for (k in 0 until m.size()) parts += "MFR 0x%04X: %s".format(m.keyAt(k), hex(m.valueAt(k)))
            }
            rec.serviceData?.forEach { (u, v) -> parts += "SVC ${shortUuid(u.uuid.toString())}: ${hex(v)}" }
            if (parts.isNotEmpty()) {
                val a = Advert(r.device.address, rec.deviceName, r.rssi, parts.joinToString("\n"), System.currentTimeMillis())
                _adverts.update { it + (a.address to a) }
            }
        }
        rec.getManufacturerSpecificData(0x004C)?.let { BudsDecoder.fromApple(it) }?.let { assignBuds(it, r.rssi, apple = true) }
        rec.getServiceData(FAST_PAIR)?.let { BudsDecoder.fromFastPair(it) }?.let { assignBuds(it, r.rssi, apple = false) }
    }

    private fun hex(b: ByteArray?): String = b?.joinToString(" ") { "%02X".format(it) } ?: ""

    /** الإعلان جاي من عنوان BLE عشوائي، فبنربطه بالسماعة المتصلة (الأقرب منطقياً). */
    private fun assignBuds(b: BudsBattery, rssi: Int, apple: Boolean) {
        if (rssi < -78) return
        val connected = _devices.value.values.filter { it.connected && it.kind == Kind.HEADPHONES }
        if (connected.isEmpty()) return
        val appleLike = connected.filter { it.name.lowercase().let { n -> "airpods" in n || "beats" in n } }
        val target = when {
            apple && appleLike.isNotEmpty() -> appleLike.first()
            apple -> return
            else -> connected.firstOrNull { it.address == _activeAudio.value } ?: connected.first()
        }
        _buds.update { it + (target.address to b) }
        if (target.battery == null) b.average?.let { avg -> BatteryLog.add(target.address, avg) }
    }

    /** مراقبة خفيفة (Low power) لإعلانات البطارية — بتشتغل بس لما تكون سماعة متصلة. */
    fun setBudsWatch(on: Boolean) {
        if (on == budsWatching || !hasScanPerm()) return
        val scanner = try { adapter?.bluetoothLeScanner } catch (_: Throwable) { null } ?: return
        try {
            if (on) {
                val filters = listOf(
                    ScanFilter.Builder().setManufacturerData(0x004C, ByteArray(0)).build(),
                    ScanFilter.Builder().setServiceData(FAST_PAIR, ByteArray(0)).build(),
                )
                scanner.startScan(filters, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build(), budsCallback)
            } else {
                scanner.stopScan(budsCallback)
            }
            budsWatching = on
        } catch (_: Throwable) {
        }
    }

    /** مختبر البطارية: التقاط كل الإعلانات القريبة لمدة 20 ثانية. */
    fun captureAdverts() {
        val scanner = try { adapter?.bluetoothLeScanner } catch (_: Throwable) { null } ?: return
        _adverts.value = emptyMap()
        _capturing.value = true
        try {
            scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), captureCallback)
        } catch (_: Throwable) {
            _capturing.value = false
            return
        }
        main.postDelayed({
            try { scanner.stopScan(captureCallback) } catch (_: Throwable) {}
            _capturing.value = false
        }, 20_000)
    }

    private val captureCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, r: ScanResult) = handleAdvert(r)
    }

    private val stopRunnable = Runnable { stopScan() }

    fun startScan() {
        val ad = adapter ?: return
        if (!hasScanPerm() || !ad.isEnabled) return
        try {
            if (ad.isDiscovering) ad.cancelDiscovery()
            ad.startDiscovery()
        } catch (_: Throwable) {
        }
        try {
            ad.bluetoothLeScanner?.startScan(
                null,
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
                leCallback,
            )
        } catch (_: Throwable) {
        }
        _scanning.value = true
        main.removeCallbacks(stopRunnable)
        main.postDelayed(stopRunnable, 15_000)
    }

    fun stopScan() {
        main.removeCallbacks(stopRunnable)
        val ad = adapter
        try { ad?.cancelDiscovery() } catch (_: Throwable) {}
        try { ad?.bluetoothLeScanner?.stopScan(leCallback) } catch (_: Throwable) {}
        _scanning.value = false
    }

    // ------------------------------------------------------------------ اقتران
    fun pair(address: String): Boolean = try {
        stopScan()
        adapter?.getRemoteDevice(address)?.createBond() == true
    } catch (_: Throwable) {
        false
    }

    fun unpair(address: String): Boolean = try {
        val d = adapter?.getRemoteDevice(address) ?: throw IllegalStateException()
        (d.javaClass.getMethod("removeBond").invoke(d) as Boolean).also { main.postDelayed({ refresh() }, 800) }
    } catch (_: Throwable) {
        false
    }

    // ------------------------------------------------------------------ قراءة معلومات من داخل الجهاز (BLE)
    private val gattWanted = linkedMapOf(
        "2A29" to "الشركة المصنّعة",
        "2A24" to "رقم الموديل",
        "2A25" to "الرقم التسلسلي",
        "2A27" to "نسخة الهاردوير",
        "2A26" to "نسخة الفيرموير",
        "2A28" to "نسخة السوفتوير",
        "2A19" to "البطارية",
    )

    /** بيتصل بالجهاز عن طريق BLE وبيقرأ "بطاقة معلوماته" الرسمية: الشركة، الموديل، الفيرموير، البطارية. */
    fun readGattInfo(address: String, done: (String?) -> Unit) {
        val ad = adapter ?: return done("البلوتوث مطفي")
        val dev = try { ad.getRemoteDevice(address) } catch (_: Throwable) { return done("عنوان غير صالح") }
        val result = linkedMapOf<String, String>()
        val queue = ArrayDeque<BluetoothGattCharacteristic>()
        var finished = false
        var gattRef: BluetoothGatt? = null
        lateinit var timeout: Runnable

        fun finish(err: String?) {
            main.post {
                if (finished) return@post
                finished = true
                main.removeCallbacks(timeout)
                try {
                    gattRef?.disconnect()
                    gattRef?.close()
                } catch (_: Throwable) {
                }
                if (result.isNotEmpty()) {
                    _devices.value[address]?.let { old ->
                        val batt = result["البطارية"]?.removeSuffix("%")?.toIntOrNull()
                        put(old.copy(gatt = old.gatt + result, battery = batt ?: old.battery))
                    }
                    done(null)
                } else {
                    done(err ?: "الجهاز ما أعطى أي معلومات")
                }
            }
        }

        fun next(g: BluetoothGatt) {
            val ch = queue.removeFirstOrNull()
            if (ch == null) {
                finish(null)
                return
            }
            val ok = try { g.readCharacteristic(ch) } catch (_: Throwable) { false }
            if (!ok) next(g)
        }

        fun record(ch: BluetoothGattCharacteristic, value: ByteArray?) {
            if (value == null || value.isEmpty()) return
            val key = shortUuid(ch.uuid.toString())
            val label = gattWanted[key] ?: return
            result[label] = if (key == "2A19") "${value[0].toInt() and 0xFF}%"
            else String(value, Charsets.UTF_8).trim { it <= ' ' || it == '\u0000' }
        }

        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    val ok = try { g.discoverServices() } catch (_: Throwable) { false }
                    if (!ok) finish("ما قدرت أقرأ خدمات الجهاز")
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    finish("انقطع الاتصال مع الجهاز")
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                for (s in g.services) for (c in s.characteristics) {
                    val readable = (c.properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0
                    if (readable && gattWanted.containsKey(shortUuid(c.uuid.toString()))) queue.add(c)
                }
                next(g)
            }

            // النسخة القديمة من الدالة — أندرويد 12 وأقدم (زي جوالك)
            @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
            override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) record(c, c.value)
                next(g)
            }

            override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) record(c, value)
                next(g)
            }
        }

        timeout = Runnable { finish("الجهاز ما رد خلال 20 ثانية — قرّبه من الجوال وجرّب كمان مرة") }
        main.postDelayed(timeout, 20_000)
        gattRef = try {
            dev.connectGatt(app, false, cb, BluetoothDevice.TRANSPORT_LE)
        } catch (_: Throwable) {
            null
        }
        if (gattRef == null) finish("ما قدرت أتصل بالجهاز")
    }
}

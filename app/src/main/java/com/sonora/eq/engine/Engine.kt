package com.sonora.eq.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.Settings
import android.util.Log
import com.sonora.eq.model.AppState
import com.sonora.eq.model.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import kotlin.math.log10

/**
 * Motor: guarda as sessões de áudio abertas (por broadcast dos players ou pelo modo legado),
 * resolve a configuração de cada uma (fonte × dispositivo) e aplica as cadeias de efeitos.
 */
object Engine {
    private const val TAG = "Sonora"

    private lateinit var app: Context
    private lateinit var am: AudioManager
    private val thread = HandlerThread("sonora-engine").apply { start() }
    private val h = Handler(thread.looper)
    private val scanThread = HandlerThread("sonora-scan").apply { start() }
    private val scanH = Handler(scanThread.looper)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchJob: Job? = null

    /** sessão → pacote (null = desconhecido / sessão global 0) */
    private val sessions = HashMap<Int, String?>()
    private val legacySessions = HashSet<Int>()
    private val chains = HashMap<Int, EffectChain>()

    @Volatile var running = false; private set
    private var outType = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        am = app.getSystemService(AudioManager::class.java)
    }

    // ------------------------------------------------------------ ciclo de vida

    fun start() {
        if (running) return
        running = true
        am.registerAudioDeviceCallback(deviceCb, Handler(Looper.getMainLooper()))
        am.registerAudioPlaybackCallback(playbackCb, Handler(Looper.getMainLooper()))
        app.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObs)
        refreshDevice()
        refreshPermissions()
        watchJob = scope.launch {
            Store.state
                .map { s -> listOf(s.master, s.global, s.slots, s.prioritySource, s.deviceKey, s.buffer, s.session0, s.legacy) }
                .distinctUntilChanged()
                .collectLatest { delay(40); h.post { applyAll() }; scanSoon() }
        }
        scanSoon()
    }

    fun stop() {
        if (!running) return
        running = false
        watchJob?.cancel()
        runCatching { am.unregisterAudioDeviceCallback(deviceCb) }
        runCatching { am.unregisterAudioPlaybackCallback(playbackCb) }
        runCatching { app.contentResolver.unregisterContentObserver(volumeObs) }
        h.post {
            chains.values.forEach { it.release() }
            chains.clear(); sessions.clear(); legacySessions.clear()
            Store.runtime { it.copy(sessions = 0) }
        }
    }

    // ------------------------------------------------------------ sessões

    fun openSession(session: Int, pkg: String?) = h.post {
        if (session < 0) return@post
        sessions[session] = pkg ?: sessions[session]
        sessions[session]?.let { p -> if (Store.now.nowPkg != p) Store.runtime { it.copy(nowPkg = p) } }
        applyOne(session)
        publishCount()
    }

    fun closeSession(session: Int) = h.post {
        sessions.remove(session); legacySessions.remove(session)
        chains.remove(session)?.release()
        publishCount()
    }

    private fun publishCount() = Store.runtime { it.copy(sessions = sessions.size) }

    private fun ctx(s: AppState): EffectChain.Ctx {
        val sr = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC).coerceAtLeast(8000)
        val frame = s.buffer * 1024f * 1000f / sr
        return EffectChain.Ctx(Dsp.GRID_HI, frame, volumeDb())
    }

    private fun applyOne(session: Int) {
        val s = Store.now
        if (!running || !s.master) { chains.remove(session)?.release(); return }
        val c = chains.getOrPut(session) { EffectChain(session, sessions[session]) }
        c.apply(Store.resolve(sessions[session], s), ctx(s))
    }

    private fun applyAll() {
        val s = Store.now
        if (s.session0) { if (!sessions.containsKey(0)) sessions[0] = null }
        else if (sessions.containsKey(0) && !legacySessions.contains(0)) { sessions.remove(0); chains.remove(0)?.release() }
        if (!running || !s.master) {
            chains.values.forEach { it.release() }; chains.clear()
        } else {
            val ctx = ctx(s)
            sessions.forEach { (id, pkg) ->
                val c = chains.getOrPut(id) { EffectChain(id, pkg) }
                c.apply(Store.resolve(pkg, s), ctx)
            }
        }
        publishCount()
    }

    // ------------------------------------------------------------ volume (para o loudness)

    private fun volumeDb(): Float {
        val idx = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return runCatching { am.getStreamVolumeDb(AudioManager.STREAM_MUSIC, idx, outType) }
            .getOrNull()?.takeIf { it.isFinite() }
            ?: if (idx == 0) -96f else (40f * log10(idx.toFloat() / max))
    }

    private val volumeObs = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (Store.now.let { s -> s.global.fx.loudOn || s.slots.values.any { it.s.fx.loudOn } }) h.post { applyAll() }
        }
    }

    // ------------------------------------------------------------ dispositivo de saída

    private val deviceCb = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = refreshDevice()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = refreshDevice()
    }

    private val order = listOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE_HEADSET */, 27 /* BLE_SPEAKER */,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_HDMI,
    )

    fun refreshDevice() {
        val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val d = order.firstNotNullOfOrNull { t -> outs.firstOrNull { it.type == t } }
        val (key, name) = if (d == null) {
            outType = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            "dev:speaker" to "Alto-falante do celular"
        } else when (d.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26, 27 -> {
                val n = d.productName?.toString()?.ifBlank { null } ?: "Bluetooth"
                "dev:bt:$n" to n
            }
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "dev:wired" to "Fone com fio"
            AudioDeviceInfo.TYPE_HDMI -> "dev:hdmi" to "HDMI"
            else -> {
                val n = d.productName?.toString()?.ifBlank { null } ?: "USB"
                "dev:usb:$n" to n
            }
        }
        if (d != null) outType = d.type
        if (Store.now.deviceKey != key || !Store.now.devices.containsKey(key)) Store.rememberDevice(key, name)
    }

    // ------------------------------------------------------------ modo legado (permissão DUMP)

    private val playbackCb = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) = scanSoon()
    }

    fun refreshPermissions() {
        val granted = app.checkSelfPermission(Manifest.permission.DUMP) == PackageManager.PERMISSION_GRANTED
        Store.runtime { it.copy(dumpGranted = granted) }
    }

    private val scanTask = Runnable { scanLegacy() }
    fun scanSoon() { scanH.removeCallbacks(scanTask); scanH.postDelayed(scanTask, 300) }

    private val sessionRx = Regex("Session\\sID:\\s(\\d+);?\\sUID:?\\s(\\d+)")

    private fun scanLegacy() {
        val s = Store.now
        if (!running || !s.legacy || !s.dumpGranted) return
        val text = dump("media.audio_policy") ?: return
        val found = HashMap<Int, String?>()
        val myUid = Process.myUid()
        sessionRx.findAll(text).forEach { m ->
            val id = m.groupValues[1].toIntOrNull() ?: return@forEach
            val uid = m.groupValues[2].toIntOrNull() ?: return@forEach
            if (id <= 0 || uid < Process.FIRST_APPLICATION_UID || uid == myUid) return@forEach
            found[id] = app.packageManager.getPackagesForUid(uid)?.firstOrNull()
        }
        h.post {
            found.forEach { (id, pkg) -> if (!sessions.containsKey(id)) { sessions[id] = pkg; legacySessions += id; applyOne(id) } }
            found.maxByOrNull { it.key }?.value?.let { p -> if (Store.now.nowPkg != p) Store.runtime { it.copy(nowPkg = p) } }
            legacySessions.toList().forEach { id ->
                if (!found.containsKey(id)) { legacySessions -= id; sessions.remove(id); chains.remove(id)?.release() }
            }
            publishCount()
        }
    }

    private fun dump(service: String): String? = try {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, service) as? IBinder
        if (binder == null) null else {
            val pipe = ParcelFileDescriptor.createPipe()
            binder.dumpAsync(pipe[1].fileDescriptor, arrayOf())
            pipe[1].close()
            val out = ByteArrayOutputStream()
            ParcelFileDescriptor.AutoCloseInputStream(pipe[0]).use { it.copyTo(out) }
            out.toString(Charsets.UTF_8.name())
        }
    } catch (t: Throwable) {
        Log.w(TAG, "dump falhou: ${t.message}"); null
    }
}

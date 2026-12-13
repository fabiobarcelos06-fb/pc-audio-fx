package com.sonora.eq.model

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Configuração gravada para um dispositivo ou uma fonte de áudio ("última configuração definida para ele"). */
data class Slot(val label: String, val s: AudioSettings)

data class ThemeCfg(
    val accent: Long = 0xFF4FC3F7,
    val capLine: Long = 0xFFF2F3F5,
    val bg: Long = 0xFF0B0D10,
    val cap: Int = 0,               // 0 Clássica · 1 Alumínio · 2 Preta
    val theme: String = "Oceano",
)

data class AppState(
    // ---- gravado
    val master: Boolean = true,
    val global: AudioSettings = AudioSettings(),
    val slots: Map<String, Slot> = emptyMap(),
    val target: String = Store.GLOBAL,
    val prioritySource: Boolean = true,
    val profiles: Map<String, AudioSettings> = emptyMap(),
    val sections: Map<String, Map<String, String>> = emptyMap(),
    val theme: ThemeCfg = ThemeCfg(),
    val devices: Map<String, String> = emptyMap(),
    val legacy: Boolean = true,
    val session0: Boolean = false,
    val buffer: Int = 4,
    // ---- tempo real (não gravado)
    val deviceKey: String = "dev:speaker",
    val deviceName: String = "Alto-falante",
    val nowPkg: String? = null,
    val sessions: Int = 0,
    val dumpGranted: Boolean = false,
    val listenerOn: Boolean = false,
)

object Store {
    const val GLOBAL = "global"

    val SOURCES = linkedMapOf(
        "src:spotify" to "Spotify",
        "src:youtube" to "YouTube",
        "src:social" to "Redes sociais",
        "src:other" to "Outros apps",
    )
    private val SPOTIFY = setOf("com.spotify.music", "com.spotify.lite")
    private val YOUTUBE = setOf(
        "com.google.android.youtube", "com.google.android.apps.youtube.music",
        "com.google.android.apps.youtube.kids", "app.revanced.android.youtube",
    )
    private val SOCIAL = setOf(
        "com.facebook.katana", "com.facebook.lite", "com.facebook.orca", "com.instagram.android",
        "com.instagram.lite", "com.whatsapp", "com.whatsapp.w4b",
    )

    fun sourceOf(pkg: String?): String = when (pkg) {
        null -> "src:other"
        in SPOTIFY -> "src:spotify"
        in YOUTUBE -> "src:youtube"
        in SOCIAL -> "src:social"
        else -> "src:other"
    }

    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var saveJob: Job? = null

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> get() = _state
    val now: AppState get() = _state.value

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("sonora", Context.MODE_PRIVATE)
        val raw = prefs.getString("state", null)
        if (raw != null) runCatching { _state.value = decode(JSONObject(raw)) }
    }

    // ---------------------------------------------------------------- leitura

    fun labelOf(key: String, s: AppState = now): String = when {
        key == GLOBAL -> "Geral"
        key.startsWith("src:") -> SOURCES[key] ?: key
        else -> s.devices[key] ?: s.deviceName
    }

    /** O que a tela mostra e edita agora. */
    fun editing(s: AppState = now): AudioSettings = s.slots[s.target]?.s ?: resolveKey(s.target, s)

    private fun resolveKey(key: String, s: AppState): AudioSettings = s.slots[key]?.s ?: s.global

    /** Configuração aplicada a um app: fonte e dispositivo, conforme a prioridade escolhida. */
    fun resolve(pkg: String?, s: AppState = now): AudioSettings {
        val src = s.slots[sourceOf(pkg)]?.s
        val dev = s.slots[s.deviceKey]?.s
        return if (s.prioritySource) src ?: dev ?: s.global else dev ?: src ?: s.global
    }

    fun sectionNames(section: String): List<String> = now.sections[section]?.keys?.toList() ?: emptyList()
    fun sectionJson(section: String, name: String): JSONObject? =
        now.sections[section]?.get(name)?.let { runCatching { JSONObject(it) }.getOrNull() }

    // ---------------------------------------------------------------- escrita

    private fun set(persist: Boolean = true, f: (AppState) -> AppState) {
        _state.update(f)
        if (persist) scheduleSave()
    }

    fun runtime(f: (AppState) -> AppState) = set(false, f)

    /** Edita a configuração do alvo atual (Geral, dispositivo ou fonte) e grava como "última configuração" dele. */
    fun edit(f: (AudioSettings) -> AudioSettings) = set { s ->
        val cur = editing(s)
        val next = f(cur)
        if (s.target == GLOBAL) s.copy(global = next)
        else {
            val old = s.slots[s.target]
            val label = old?.label?.let { if (it.endsWith(" *") || it == "Personalizado") it else "$it *" } ?: "Personalizado"
            s.copy(slots = s.slots + (s.target to Slot(label, next)))
        }
    }

    fun setTarget(key: String) = set { it.copy(target = key) }
    fun setMaster(on: Boolean) = set { it.copy(master = on) }
    fun setPrioritySource(v: Boolean) = set { it.copy(prioritySource = v) }
    fun setLegacy(v: Boolean) = set { it.copy(legacy = v) }
    fun setSession0(v: Boolean) = set { it.copy(session0 = v) }
    fun setBuffer(v: Int) = set { it.copy(buffer = v.coerceIn(1, 8)) }
    fun setTheme(t: ThemeCfg) = set { it.copy(theme = t) }

    fun rememberDevice(key: String, name: String) = set { s ->
        s.copy(deviceKey = key, deviceName = name, devices = s.devices + (key to name))
    }

    fun savePreset(section: String, name: String, json: JSONObject) = set { s ->
        val m = (s.sections[section] ?: emptyMap()) + (name to json.toString())
        s.copy(sections = s.sections + (section to m))
    }

    fun deletePreset(section: String, name: String) = set { s ->
        val m = (s.sections[section] ?: emptyMap()) - name
        s.copy(sections = s.sections + (section to m))
    }

    /** Salve geral: todos os parâmetros num perfil com nome. */
    fun saveProfile(name: String) = set { s ->
        val p = LinkedHashMap(s.profiles); p[name] = editing(s)
        val slots = if (s.target != GLOBAL) s.slots + (s.target to Slot(name, editing(s))) else s.slots
        s.copy(profiles = p, slots = slots)
    }

    fun deleteProfile(name: String) = set { s -> s.copy(profiles = s.profiles - name) }

    fun renameProfile(old: String, new: String) = set { s ->
        val v = s.profiles[old] ?: return@set s
        val p = LinkedHashMap<String, AudioSettings>()
        s.profiles.forEach { (k, x) -> if (k == old) p[new] = v else p[k] = x }
        s.copy(profiles = p, slots = s.slots.mapValues { (_, sl) -> if (sl.label == old) sl.copy(label = new) else sl })
    }

    /** Carrega um perfil no alvo que está sendo editado. */
    fun loadProfile(name: String) = set { s ->
        val p = s.profiles[name] ?: return@set s
        if (s.target == GLOBAL) s.copy(global = p) else s.copy(slots = s.slots + (s.target to Slot(name, p)))
    }

    /** Liga um dispositivo/fonte a um perfil (ou remove a configuração própria com null). */
    fun assign(key: String, profile: String?) = set { s ->
        if (profile == null) s.copy(slots = s.slots - key)
        else {
            val p = s.profiles[profile] ?: return@set s
            s.copy(slots = s.slots + (key to Slot(profile, p)))
        }
    }

    // ---------------------------------------------------------------- gravação

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(400)
            val json = encode(_state.value).toString()
            prefs.edit().putString("state", json).apply()
        }
    }

    private fun encode(s: AppState): JSONObject {
        val slots = JSONObject()
        s.slots.forEach { (k, v) -> slots.put(k, JSONObject().put("label", v.label).put("s", v.s.toJson())) }
        val profiles = JSONObject()
        s.profiles.forEach { (k, v) -> profiles.put(k, v.toJson()) }
        val sections = JSONObject()
        s.sections.forEach { (sec, m) -> sections.put(sec, JSONObject(m as Map<*, *>)) }
        val devices = JSONObject(s.devices as Map<*, *>)
        val t = s.theme
        return JSONObject()
            .put("v", 1)
            .put("master", s.master)
            .put("global", s.global.toJson())
            .put("slots", slots)
            .put("target", s.target)
            .put("prioritySource", s.prioritySource)
            .put("profiles", profiles)
            .put("profileOrder", org.json.JSONArray(s.profiles.keys.toList()))
            .put("sections", sections)
            .put("theme", JSONObject().put("accent", t.accent).put("capLine", t.capLine).put("bg", t.bg)
                .put("cap", t.cap).put("theme", t.theme))
            .put("devices", devices)
            .put("legacy", s.legacy)
            .put("session0", s.session0)
            .put("buffer", s.buffer)
    }

    private fun decode(o: JSONObject): AppState {
        val d = AppState()
        val slots = LinkedHashMap<String, Slot>()
        o.optJSONObject("slots")?.let { js ->
            js.keys().forEach { k ->
                val x = js.getJSONObject(k)
                slots[k] = Slot(x.optString("label", "Personalizado"), settingsFrom(x.optJSONObject("s")))
            }
        }
        val profiles = LinkedHashMap<String, AudioSettings>()
        o.optJSONObject("profiles")?.let { js ->
            val order = o.optJSONArray("profileOrder")
            val keys = if (order != null) List(order.length()) { order.getString(it) } else js.keys().asSequence().toList()
            keys.forEach { k -> js.optJSONObject(k)?.let { profiles[k] = settingsFrom(it) } }
        }
        val sections = LinkedHashMap<String, Map<String, String>>()
        o.optJSONObject("sections")?.let { js ->
            js.keys().forEach { sec ->
                val m = LinkedHashMap<String, String>()
                val x = js.getJSONObject(sec)
                x.keys().forEach { n -> m[n] = x.getString(n) }
                sections[sec] = m
            }
        }
        val devices = LinkedHashMap<String, String>()
        o.optJSONObject("devices")?.let { js -> js.keys().forEach { devices[it] = js.getString(it) } }
        val t = o.optJSONObject("theme")
        val theme = if (t == null) d.theme else ThemeCfg(
            t.optLong("accent", d.theme.accent), t.optLong("capLine", d.theme.capLine),
            t.optLong("bg", d.theme.bg), t.optInt("cap", 0), t.optString("theme", ""))
        return d.copy(
            master = o.optBoolean("master", true),
            global = settingsFrom(o.optJSONObject("global")),
            slots = slots,
            target = o.optString("target", GLOBAL),
            prioritySource = o.optBoolean("prioritySource", true),
            profiles = profiles,
            sections = sections,
            theme = theme,
            devices = devices,
            legacy = o.optBoolean("legacy", true),
            session0 = o.optBoolean("session0", false),
            buffer = o.optInt("buffer", 4),
        )
    }
}

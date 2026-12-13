package com.sonora.eq.model

import org.json.JSONArray
import org.json.JSONObject

/** Um parâmetro com chave liga/desliga própria. Desligado = usa o valor neutro do parâmetro. */
data class P(val v: Float, val on: Boolean = true)

/** Equalizador gráfico do Wavelet: 9 bandas (62,5 Hz – 16 kHz), ±7,5 dB, + pré-amplificação. */
data class Eq(
    val on: Boolean = true,
    val pre: P = P(0f),
    val g: List<Float> = List(9) { 0f },
    val preset: String = "Flat",
    val bOn: List<Boolean> = List(9) { true },   // chave liga/desliga de cada banda
) {
    /** Ganhos efetivos: banda desligada = 0 dB. */
    fun gains(): List<Float> = g.mapIndexed { i, v -> if (bOn.getOrElse(i) { true }) v else 0f }
}

/** Compressor de banda única (DynamicsProcessing MBC). Valores em unidades reais. */
data class Comp(
    val on: Boolean = false,
    val thr: P = P(-24f),     // dB   -60..0
    val ratio: P = P(4f),     // :1    1..20
    val atk: P = P(10f),      // ms    1..200
    val rel: P = P(120f),     // ms   10..1000
    val gain: P = P(4f),      // dB  -12..24
    val preset: String = "Vocal",
)

/**
 * Limiter com os MESMOS valores brutos e fórmulas do Wavelet:
 * ataque = v+1 ms · release = v+1 ms · ratio = 1+(v·0,25)² · threshold = −(v+1) dB · pós-ganho = v·0,1−5 dB
 */
data class Lim(
    val on: Boolean = false,
    val atk: P = P(1f),       // 1..100
    val rel: P = P(60f),      // 1..100
    val ratio: P = P(12f),    // 0..20
    val thr: P = P(2f),       // 1..30
    val post: P = P(50f),     // 0..100
    val preset: String = "Padrão",
)

/**
 * Ajuste de graves (Bass tuner do Wavelet): corte = v·2+10 Hz · pós-ganho = v·0,1−5 dB.
 * Reforço de graves (BassBoost): força 1..100 (×10 no efeito do Android, como no Wavelet).
 */
data class Bass(
    val on: Boolean = false,
    val type: Int = 0,        // 0 Natural · 1 Transiente · 2 Sustain
    val cut: P = P(25f),      // 0..130
    val gain: P = P(50f),     // 0..100
    val boostOn: Boolean = false,
    val boost: Float = 25f,   // 1..100
    val preset: String = "Padrão",
)

/** Demais efeitos do Wavelet. */
data class Fx(
    val loudOn: Boolean = false, val loud: Float = -20f,           // limiar de volume -50..0 dB
    val virtOn: Boolean = false, val virt: Float = 25f,            // 1..100
    val balOn: Boolean = false, val left: Float = 99f, val right: Float = 99f, // 1..99
    val attOn: Boolean = false, val attAuto: Boolean = true, val att: Float = 99f, // 1..99
    val revOn: Boolean = false, val rev: Int = 3,                  // PresetReverb 1..6
    val aeqOn: Boolean = false, val aeqName: String = "",
    val aeq: List<Pair<Float, Float>> = emptyList(),               // (Hz, dB)
)

data class AudioSettings(
    val eq: Eq = Eq(),
    val comp: Comp = Comp(),
    val lim: Lim = Lim(),
    val bass: Bass = Bass(),
    val fx: Fx = Fx(),
)

// ---------------------------------------------------------------- JSON

private fun P.j() = JSONObject().put("v", v.toDouble()).put("on", on)
private fun JSONObject.p(k: String, d: P): P =
    optJSONObject(k)?.let { P(it.optDouble("v", d.v.toDouble()).toFloat(), it.optBoolean("on", d.on)) } ?: d
private fun JSONObject.f(k: String, d: Float) = optDouble(k, d.toDouble()).toFloat()

fun Eq.toJson(): JSONObject = JSONObject().put("on", on).put("pre", pre.j())
    .put("g", JSONArray(g.map { it.toDouble() })).put("preset", preset).put("bOn", JSONArray(bOn))
fun eqFrom(o: JSONObject?, d: Eq = Eq()): Eq {
    if (o == null) return d
    val arr = o.optJSONArray("g")
    // versões antigas tinham 10 bandas (com 31 Hz): descarta a primeira e limita a ±7,5 dB
    val g = if (arr == null || arr.length() < 9) d.g else {
        val off = arr.length() - 9
        List(9) { arr.getDouble(it + off).toFloat().coerceIn(-7.5f, 7.5f) }
    }
    val ba = o.optJSONArray("bOn")
    val bOn = if (ba == null || ba.length() < 9) d.bOn else { val off = ba.length() - 9; List(9) { ba.getBoolean(it + off) } }
    return Eq(o.optBoolean("on", d.on), o.p("pre", d.pre), g, o.optString("preset", d.preset), bOn)
}

fun Comp.toJson(): JSONObject = JSONObject().put("on", on).put("thr", thr.j()).put("ratio", ratio.j())
    .put("atk", atk.j()).put("rel", rel.j()).put("gain", gain.j()).put("preset", preset)
fun compFrom(o: JSONObject?, d: Comp = Comp()): Comp = if (o == null) d else Comp(
    o.optBoolean("on", d.on), o.p("thr", d.thr), o.p("ratio", d.ratio), o.p("atk", d.atk),
    o.p("rel", d.rel), o.p("gain", d.gain), o.optString("preset", d.preset))

fun Lim.toJson(): JSONObject = JSONObject().put("on", on).put("atk", atk.j()).put("rel", rel.j())
    .put("ratio", ratio.j()).put("thr", thr.j()).put("post", post.j()).put("preset", preset)
fun limFrom(o: JSONObject?, d: Lim = Lim()): Lim = if (o == null) d else Lim(
    o.optBoolean("on", d.on), o.p("atk", d.atk), o.p("rel", d.rel), o.p("ratio", d.ratio),
    o.p("thr", d.thr), o.p("post", d.post), o.optString("preset", d.preset))

fun Bass.toJson(): JSONObject = JSONObject().put("on", on).put("type", type).put("cut", cut.j())
    .put("gain", gain.j()).put("boostOn", boostOn).put("boost", boost.toDouble()).put("preset", preset)
fun bassFrom(o: JSONObject?, d: Bass = Bass()): Bass = if (o == null) d else Bass(
    o.optBoolean("on", d.on), o.optInt("type", d.type), o.p("cut", d.cut), o.p("gain", d.gain),
    o.optBoolean("boostOn", d.boostOn), o.f("boost", d.boost), o.optString("preset", d.preset))

fun Fx.toJson(): JSONObject = JSONObject()
    .put("loudOn", loudOn).put("loud", loud.toDouble())
    .put("virtOn", virtOn).put("virt", virt.toDouble())
    .put("balOn", balOn).put("left", left.toDouble()).put("right", right.toDouble())
    .put("attOn", attOn).put("attAuto", attAuto).put("att", att.toDouble())
    .put("revOn", revOn).put("rev", rev)
    .put("aeqOn", aeqOn).put("aeqName", aeqName)
    .put("aeq", JSONArray(aeq.map { JSONArray().put(it.first.toDouble()).put(it.second.toDouble()) }))
fun fxFrom(o: JSONObject?, d: Fx = Fx()): Fx {
    if (o == null) return d
    val arr = o.optJSONArray("aeq")
    val aeq = if (arr == null) d.aeq else List(arr.length()) {
        val p = arr.getJSONArray(it); p.getDouble(0).toFloat() to p.getDouble(1).toFloat()
    }
    return Fx(
        o.optBoolean("loudOn", d.loudOn), o.f("loud", d.loud),
        o.optBoolean("virtOn", d.virtOn), o.f("virt", d.virt),
        o.optBoolean("balOn", d.balOn), o.f("left", d.left), o.f("right", d.right),
        o.optBoolean("attOn", d.attOn), o.optBoolean("attAuto", d.attAuto), o.f("att", d.att),
        o.optBoolean("revOn", d.revOn), o.optInt("rev", d.rev),
        o.optBoolean("aeqOn", d.aeqOn), o.optString("aeqName", d.aeqName), aeq)
}

fun AudioSettings.toJson(): JSONObject = JSONObject().put("eq", eq.toJson()).put("comp", comp.toJson())
    .put("lim", lim.toJson()).put("bass", bass.toJson()).put("fx", fx.toJson())
fun settingsFrom(o: JSONObject?): AudioSettings = if (o == null) AudioSettings() else AudioSettings(
    eqFrom(o.optJSONObject("eq")), compFrom(o.optJSONObject("comp")), limFrom(o.optJSONObject("lim")),
    bassFrom(o.optJSONObject("bass")), fxFrom(o.optJSONObject("fx")))

// ---------------------------------------------------------------- Presets prontos

object Presets {
    /** 9 bandas do Wavelet (62,5 Hz – 16 kHz). Inclui os 12 presets do próprio Wavelet. */
    val eq: LinkedHashMap<String, List<Float>> = linkedMapOf(
        "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Rock" to listOf(4f, 3f, 1f, -1f, -1f, 1f, 3f, 4f, 5f),
        "Pop" to listOf(1f, 3f, 4f, 3f, 1f, -1f, -1f, 0f, 1f),
        "Jazz" to listOf(2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f),
        "Clássica" to listOf(3f, 2f, 1f, -1f, -1f, 0f, 2f, 3f, 4f),
        "Eletrônica" to listOf(4f, 1f, 0f, -2f, 2f, 1f, 1f, 4f, 5f),
        "Escuro" to listOf(4f, 3f, 2f, 1f, 0f, -1f, -2f, -3f, -4f),
        "Brilhante" to listOf(-4f, -3f, -2f, -1f, 0f, 1f, 2f, 3f, 4f),
        "Graves+" to listOf(5.5f, 4.5f, 1.5f, 0.2f, 0f, 0f, 0f, 0f, 0f),
        "Graves−" to listOf(-5.5f, -4.5f, -1.5f, -0.2f, 0f, 0f, 0f, 0f, 0f),
        "Agudos+" to listOf(0f, 0f, 0f, 0f, 0f, 0.2f, 1.5f, 5.3f, 3.8f),
        "Agudos−" to listOf(0f, 0f, 0f, 0f, 0f, -0.2f, -1.5f, -5.3f, -3.8f),
        "Vocal" to listOf(-1f, -1.1f, -0.6f, 0.7f, 3.1f, 4.6f, 3.3f, 0.6f, 0f),
        "Formato M" to listOf(-3f, 0f, 2.8f, 0.5f, -2f, 0.5f, 2.8f, 0f, -3f),
        "Formato U" to listOf(4f, 0f, -2f, -2.6f, -2.7f, -2.6f, -2f, 0f, 4f),
        "Formato V" to listOf(4f, 2.9f, 0.2f, -2.3f, -4f, -2.3f, 0.2f, 2.9f, 4f),
        "Formato W" to listOf(3f, 0f, -2.8f, -0.5f, 2f, -0.5f, -2.8f, 0f, 3f),
    )

    /** thr dB, ratio, ataque ms, release ms, ganho dB */
    val comp: LinkedHashMap<String, List<Float>> = linkedMapOf(
        "Suave" to listOf(-18f, 2f, 20f, 200f, 2f),
        "Vocal" to listOf(-22f, 3f, 8f, 120f, 4f),
        "Broadcast" to listOf(-28f, 6f, 4f, 80f, 6f),
        "Noturno" to listOf(-36f, 8f, 5f, 250f, 8f),
        "Punch" to listOf(-20f, 4f, 30f, 90f, 3f),
    )

    fun compOf(name: String, on: Boolean): Comp {
        val v = comp[name] ?: comp.getValue("Vocal")
        return Comp(on, P(v[0]), P(v[1]), P(v[2]), P(v[3]), P(v[4]), name)
    }

    /** Tipos do Ajuste de graves (iguais ao Wavelet): ataque; release; ratio; threshold; noise gate; expander */
    val bassTypes = listOf(
        floatArrayOf(3f, 80f, 1f, -45f, -90f, 1f),
        floatArrayOf(0.01f, 15f, 1f, -15f, -15f, 0.95f),
        floatArrayOf(30f, 100f, 0.925f, -60f, -30f, 1f),
    )
    val bassTypeNames = listOf("Natural", "Transiente", "Sustain")
    val reverbNames = listOf("Sala pequena", "Sala média", "Sala grande", "Salão médio", "Salão grande", "Placa")
}

/** Conversões usadas pela interface e pelo motor (mesmas fórmulas do Wavelet). */
object Units {
    fun limAttackMs(v: Float) = v + 1f
    fun limReleaseMs(v: Float) = v + 1f
    fun limRatio(v: Float) = 1f + (v * 0.25f) * (v * 0.25f)
    fun limThresholdDb(v: Float) = -(v + 1f)
    fun postGainDb(v: Float) = v * 0.1f - 5f
    fun bassCutoffHz(v: Float) = v * 2f + 10f
    fun channelGainDb(v: Float) = v * 0.1f - 10f
    fun attenuationDb(v: Float) = v * 0.1f - 10f
}

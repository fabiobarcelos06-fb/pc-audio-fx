package com.sonora.eq.engine

import com.sonora.eq.model.AudioSettings
import com.sonora.eq.model.Units
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Matemática do motor, no mesmo esquema do Wavelet: as curvas (equalizador gráfico, AutoEq e
 * loudness) são somadas e espalhadas numa grade densa de bandas do pré-EQ do DynamicsProcessing
 * (127 bandas de 20 Hz a 19.871 Hz; 32 bandas no modo de baixa latência).
 */
object Dsp {
    val EQ_FREQS = floatArrayOf(31.25f, 62.5f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    val EQ_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    private fun logGrid(n: Int): FloatArray {
        val a = ln(20.0); val b = ln(19871.0)
        return FloatArray(n) { exp(a + (b - a) * it / (n - 1)).roundToInt().toFloat() }
    }

    val GRID_HI: FloatArray = logGrid(127)
    val GRID_LO: FloatArray = logGrid(32)

    // ------------------------------------------------------------ interpolação

    /** Interpolação cúbica monotônica (Fritsch–Carlson) em x = ln(f). */
    fun monotone(xs: DoubleArray, ys: DoubleArray, x: Double): Double {
        val n = xs.size
        if (x <= xs[0]) return ys[0]
        if (x >= xs[n - 1]) return ys[n - 1]
        val d = DoubleArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
        val m = DoubleArray(n)
        m[0] = d[0]; m[n - 1] = d[n - 2]
        for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0) 0.0 else (d[i - 1] + d[i]) / 2
        for (i in 0 until n - 1) {
            if (d[i] == 0.0) { m[i] = 0.0; m[i + 1] = 0.0; continue }
            val a = m[i] / d[i]; val b = m[i + 1] / d[i]
            val s = a * a + b * b
            if (s > 9) { val t = 3 / Math.sqrt(s); m[i] = t * a * d[i]; m[i + 1] = t * b * d[i] }
        }
        var k = 0
        while (k < n - 2 && x > xs[k + 1]) k++
        val h = xs[k + 1] - xs[k]; val t = (x - xs[k]) / h
        val t2 = t * t; val t3 = t2 * t
        return (2 * t3 - 3 * t2 + 1) * ys[k] + (t3 - 2 * t2 + t) * h * m[k] +
            (-2 * t3 + 3 * t2) * ys[k + 1] + (t3 - t2) * h * m[k + 1]
    }

    /** Curva do equalizador gráfico (sem pré-amp). Âncora em 0 dB a 32 kHz, como no Wavelet. */
    fun eqCurve(g: List<Float>, grid: FloatArray): FloatArray {
        val xs = DoubleArray(EQ_FREQS.size + 2)
        val ys = DoubleArray(EQ_FREQS.size + 2)
        xs[0] = ln(10.0); ys[0] = g[0].toDouble()
        for (i in EQ_FREQS.indices) { xs[i + 1] = ln(EQ_FREQS[i].toDouble()); ys[i + 1] = g[i].toDouble() }
        xs[xs.size - 1] = ln(32000.0); ys[ys.size - 1] = 0.0
        return FloatArray(grid.size) { monotone(xs, ys, ln(grid[it].toDouble())).toFloat() }
    }

    /** Curva AutoEq (pares Hz/dB) interpolada linearmente em log-frequência. */
    fun aeqCurve(points: List<Pair<Float, Float>>, grid: FloatArray): FloatArray {
        if (points.size < 2) return FloatArray(grid.size)
        val p = points.sortedBy { it.first }
        return FloatArray(grid.size) { i ->
            val x = ln(grid[i].toDouble())
            if (x <= ln(p.first().first.toDouble())) return@FloatArray p.first().second
            if (x >= ln(p.last().first.toDouble())) return@FloatArray p.last().second
            var k = 0
            while (k < p.size - 2 && x > ln(p[k + 1].first.toDouble())) k++
            val x0 = ln(p[k].first.toDouble()); val x1 = ln(p[k + 1].first.toDouble())
            val t = ((x - x0) / (x1 - x0)).toFloat()
            p[k].second + (p[k + 1].second - p[k].second) * t
        }
    }

    // ------------------------------------------------------------ loudness (ISO 226:2003)

    private val ISO_F = doubleArrayOf(20.0, 25.0, 31.5, 40.0, 50.0, 63.0, 80.0, 100.0, 125.0, 160.0, 200.0, 250.0,
        315.0, 400.0, 500.0, 630.0, 800.0, 1000.0, 1250.0, 1600.0, 2000.0, 2500.0, 3150.0, 4000.0, 5000.0, 6300.0,
        8000.0, 10000.0, 12500.0)
    private val ISO_AF = doubleArrayOf(0.532, 0.506, 0.480, 0.455, 0.432, 0.409, 0.387, 0.367, 0.349, 0.330, 0.315,
        0.301, 0.288, 0.276, 0.267, 0.259, 0.253, 0.250, 0.246, 0.244, 0.243, 0.243, 0.243, 0.242, 0.242, 0.245,
        0.254, 0.271, 0.301)
    private val ISO_LU = doubleArrayOf(-31.6, -27.2, -23.0, -19.1, -15.9, -13.0, -10.3, -8.1, -6.2, -4.5, -3.1, -2.0,
        -1.1, -0.4, 0.0, 0.3, 0.5, 0.0, -2.7, -4.1, -1.0, 1.7, 2.5, 1.2, -2.1, -7.1, -11.2, -10.7, -3.1)
    private val ISO_TF = doubleArrayOf(78.5, 68.7, 59.5, 51.1, 44.0, 37.5, 31.5, 26.5, 22.1, 17.9, 14.4, 11.4, 8.6,
        6.2, 4.4, 3.0, 2.2, 2.4, 3.5, 1.7, -1.3, -4.2, -6.0, -5.4, -1.5, 6.0, 12.6, 13.9, 12.3)

    private fun spl(i: Int, phon: Double): Double {
        val af = 4.47e-3 * (10.0.pow(0.025 * phon) - 1.15) +
            (0.4 * 10.0.pow((ISO_TF[i] + ISO_LU[i]) / 10 - 9)).pow(ISO_AF[i])
        return 10 / ISO_AF[i] * log10(af) - ISO_LU[i] + 94
    }

    /**
     * Compensação de loudness: diferença entre a curva de igual audibilidade do nível de referência
     * (80 phon) e a do nível atual, normalizada em 1 kHz. Abaixo do limiar de volume a compensação cresce.
     */
    fun loudness(thresholdDb: Float, volumeDb: Float, grid: FloatArray): FloatArray {
        val deficit = (thresholdDb - volumeDb).coerceIn(0f, 60f).toDouble()
        if (deficit <= 0.0) return FloatArray(grid.size)
        val ref = 80.0; val cur = max(20.0, ref - deficit)
        val k1 = ISO_F.indexOfFirst { it == 1000.0 }
        val diff = DoubleArray(ISO_F.size) { (spl(it, cur) - spl(k1, cur)) - (spl(it, ref) - spl(k1, ref)) }
        val xs = DoubleArray(ISO_F.size) { ln(ISO_F[it]) }
        return FloatArray(grid.size) { monotone(xs, diff, ln(grid[it].toDouble())).toFloat().coerceIn(-6f, 24f) }
    }

    // ------------------------------------------------------------ soma do pré-EQ e atenuação automática

    class PreEq(val gains: FloatArray, val autoAttenuation: Float)

    fun preEq(s: AudioSettings, grid: FloatArray, volumeDb: Float): PreEq {
        val out = FloatArray(grid.size)
        if (s.eq.on) {
            val c = eqCurve(s.eq.gains(), grid)
            val pre = if (s.eq.pre.on) s.eq.pre.v else 0f
            for (i in out.indices) out[i] += c[i] + pre
        }
        if (s.fx.aeqOn && s.fx.aeq.isNotEmpty()) {
            val c = aeqCurve(s.fx.aeq, grid)
            for (i in out.indices) out[i] += c[i]
        }
        if (s.fx.loudOn) {
            val c = loudness(s.fx.loud, volumeDb, grid)
            for (i in out.indices) out[i] += c[i]
        }
        // Atenuação automática do Wavelet: −(maior ganho somado entre as bandas, incluindo o
        // pós-ganho do ajuste de graves abaixo do corte, + pós-ganho positivo do limiter).
        var peak = Float.NEGATIVE_INFINITY
        val cut = Units.bassCutoffHz(s.bass.cut.v)
        val bassGain = if (s.bass.on && s.bass.gain.on) Units.postGainDb(s.bass.gain.v) else 0f
        for (i in out.indices) {
            val b = if (grid[i] <= cut) bassGain else 0f
            peak = max(peak, out[i] + b)
        }
        if (s.lim.on && s.lim.post.on) peak += max(Units.postGainDb(s.lim.post.v), 0f)
        return PreEq(out, -peak)
    }

    /** Para o desenho: curva do EQ em N pontos de 20 Hz a 20 kHz, incluindo a pré-amp. */
    fun displayCurve(g: List<Float>, pre: Float, n: Int): FloatArray {
        val grid = FloatArray(n) { exp(ln(20.0) + (ln(20000.0) - ln(20.0)) * it / (n - 1)).toFloat() }
        val c = eqCurve(g, grid)
        return FloatArray(n) { c[it] + pre }
    }

    fun fmt(v: Float, decimals: Int = 1): String {
        val r = if (decimals == 0) v.roundToInt().toString()
        else String.format(java.util.Locale.US, "%.${decimals}f", v).trimEnd('0').trimEnd('.')
        return if (r == "-0") "0" else r
    }

    fun signed(v: Float, decimals: Int = 1): String { val s = fmt(v, decimals); return if (v > 0.0001f) "+$s" else s }

    @Suppress("unused") private fun clamp(v: Float, a: Float, b: Float) = min(b, max(a, v))
    @Suppress("unused") private fun near(a: Float, b: Float) = abs(a - b) < 1e-3
}

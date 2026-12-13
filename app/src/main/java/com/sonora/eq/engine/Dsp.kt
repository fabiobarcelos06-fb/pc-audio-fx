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
    /** As 9 bandas do equalizador gráfico do Wavelet, faixa de ±7,5 dB. */
    val EQ_FREQS = floatArrayOf(62.5f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    val EQ_LABELS = listOf("62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    const val EQ_BANDS = 9
    const val EQ_MAX = 7.5f

    /** Grade de 127 bandas do pré-EQ (a mesma do Wavelet, 20 Hz – 19.871 Hz). */
    val GRID_HI: FloatArray = floatArrayOf(
        20f, 21f, 22f, 23f, 24f, 26f, 27f, 29f, 30f, 32f, 34f, 36f, 38f, 40f, 43f, 45f, 48f, 50f, 53f, 56f, 59f, 63f, 66f, 70f, 74f, 78f, 83f, 87f, 92f, 97f, 103f, 109f, 115f, 121f, 128f, 136f, 143f, 151f, 160f, 169f, 178f, 188f, 199f, 210f, 222f, 235f, 248f, 262f, 277f, 292f, 309f, 326f, 345f, 364f, 385f, 406f, 429f, 453f, 479f, 506f, 534f, 565f, 596f, 630f, 665f, 703f, 743f, 784f, 829f, 875f, 924f, 977f, 1032f, 1090f, 1151f, 1216f, 1284f, 1357f, 1433f, 1514f, 1599f, 1689f, 1784f, 1885f, 1991f, 2103f, 2221f, 2347f, 2479f, 2618f, 2766f, 2921f, 3086f, 3260f, 3443f, 3637f, 3842f, 4058f, 4287f, 4528f, 4783f, 5052f, 5337f, 5637f, 5955f, 6290f, 6644f, 7018f, 7414f, 7831f, 8272f, 8738f, 9230f, 9749f, 10298f, 10878f, 11490f, 12137f, 12821f, 13543f, 14305f, 15110f, 15961f, 16860f, 17809f, 18812f, 19871f,
    )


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

    /**
     * Curva do equalizador gráfico exatamente como o Wavelet calcula: spline de Akima em frequência
     * LINEAR (Hz) passando por 0 Hz = 0 dB, as 9 bandas e 24 kHz = 0 dB.
     */
    fun eqCurve(g: List<Float>, grid: FloatArray): FloatArray {
        val xs = DoubleArray(EQ_BANDS + 2)
        val ys = DoubleArray(EQ_BANDS + 2)
        xs[0] = 0.0; ys[0] = 0.0
        for (i in 0 until EQ_BANDS) { xs[i + 1] = EQ_FREQS[i].toDouble(); ys[i + 1] = g.getOrElse(i) { 0f }.toDouble() }
        xs[EQ_BANDS + 1] = 24000.0; ys[EQ_BANDS + 1] = 0.0
        val spline = Akima(xs, ys)
        return FloatArray(grid.size) { spline.value(grid[it].toDouble().coerceIn(0.0, 24000.0)).toFloat() }
    }

    /** Spline de Akima (mesmo algoritmo do Apache Commons Math usado pelo Wavelet). */
    class Akima(private val x: DoubleArray, private val y: DoubleArray) {
        private val c: Array<DoubleArray>

        init {
            val n = x.size
            val diff = DoubleArray(n - 1) { (y[it + 1] - y[it]) / (x[it + 1] - x[it]) }
            val w = DoubleArray(n - 1)
            for (i in 1 until n - 1) w[i] = kotlin.math.abs(diff[i] - diff[i - 1])
            val fd = DoubleArray(n)
            for (i in 2 until n - 2) {
                val wP = w[i + 1]; val wM = w[i - 1]
                fd[i] = if (wP == 0.0 && wM == 0.0)
                    ((x[i + 1] - x[i]) * diff[i - 1] + (x[i] - x[i - 1]) * diff[i]) / (x[i + 1] - x[i - 1])
                else (wP * diff[i - 1] + wM * diff[i]) / (wP + wM)
            }
            fd[0] = three(0, 0, 1, 2); fd[1] = three(1, 0, 1, 2)
            fd[n - 2] = three(n - 2, n - 3, n - 2, n - 1); fd[n - 1] = three(n - 1, n - 3, n - 2, n - 1)
            c = Array(n - 1) { i ->
                val h = x[i + 1] - x[i]; val yv = y[i]; val yp = y[i + 1]; val d = fd[i]; val dp = fd[i + 1]
                doubleArrayOf(yv, d, (3 * (yp - yv) / h - 2 * d - dp) / h, (2 * (yv - yp) / h + d + dp) / (h * h))
            }
        }

        private fun three(p: Int, a: Int, b: Int, cc: Int): Double {
            val y0 = y[a]; val y1 = y[b]; val y2 = y[cc]
            val t = x[p] - x[a]; val t1 = x[b] - x[a]; val t2 = x[cc] - x[a]
            val aa = (y2 - y0 - (t2 / t1 * (y1 - y0))) / (t2 * t2 - t1 * t2)
            val bb = (y1 - y0 - aa * t1 * t1) / t1
            return 2 * aa * t + bb
        }

        fun value(v: Double): Double {
            var i = 0
            while (i < c.size - 1 && v >= x[i + 1]) i++
            val d = v - x[i]; val k = c[i]
            return k[0] + d * (k[1] + d * (k[2] + d * k[3]))
        }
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

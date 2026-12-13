package com.sonora.eq.engine

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.util.Log
import com.sonora.eq.model.AudioSettings
import com.sonora.eq.model.Lim
import com.sonora.eq.model.Presets
import com.sonora.eq.model.Units

/**
 * Cadeia de efeitos presa a UMA sessão de áudio (um app tocando), com prioridade máxima,
 * como o Wavelet faz: DynamicsProcessing principal (ganho de entrada/balanço → pré-EQ → MBC do
 * ajuste de graves → limiter) + efeitos clássicos do Android. O compressor usa um segundo
 * DynamicsProcessing (MBC de banda única cobrindo todo o espectro).
 */
class EffectChain(val session: Int, val pkg: String?) {

    class Ctx(val grid: FloatArray, val frameMs: Float, val volumeDb: Float)

    private var dp: DynamicsProcessing? = null
    private var dpGrid = 0
    private var dpFrame = 0f
    private var comp: DynamicsProcessing? = null
    private var boost: BassBoost? = null
    private var virt: Virtualizer? = null
    private var reverb: PresetReverb? = null

    private fun mainConfig(bands: Int, frameMs: Float) =
        DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
            true, bands,       // pré-EQ
            true, 1,           // MBC (ajuste de graves)
            false, 0,          // pós-EQ
            true,              // limiter
        ).setPreferredFrameDuration(frameMs).build()

    private fun compConfig(frameMs: Float) =
        DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
            false, 0, true, 1, false, 0, false,
        ).setPreferredFrameDuration(frameMs).build()

    fun apply(s: AudioSettings, c: Ctx) {
        applyMain(s, c)
        applyComp(s, c)
        applyClassic(s)
    }

    private fun applyMain(s: AudioSettings, c: Ctx) {
        if (dp == null || dpGrid != c.grid.size || dpFrame != c.frameMs) {
            safe { dp?.release() }
            dp = safe { DynamicsProcessing(Int.MAX_VALUE, session, mainConfig(c.grid.size, c.frameMs)) }
            dpGrid = c.grid.size; dpFrame = c.frameMs
        }
        val d = dp ?: return
        safe {
            val pre = Dsp.preEq(s, c.grid, c.volumeDb)
            val eq = DynamicsProcessing.Eq(true, true, c.grid.size)
            for (i in c.grid.indices) eq.setBand(i, DynamicsProcessing.EqBand(true, c.grid[i], pre.gains[i]))
            d.setPreEqAllChannelsTo(eq)

            // Ajuste de graves (Bass tuner) — banda única do MBC com os parâmetros do tipo escolhido.
            val b = s.bass
            val t = Presets.bassTypes[b.type.coerceIn(0, 2)]
            val mbc = DynamicsProcessing.Mbc(true, b.on, 1)
            mbc.setBand(0, DynamicsProcessing.MbcBand(
                b.on,
                Units.bassCutoffHz(if (b.cut.on) b.cut.v else 25f),
                t[0], t[1], t[2], t[3], 0f, t[4], t[5], 0f,
                if (b.gain.on) Units.postGainDb(b.gain.v) else 0f,
            ))
            d.setMbcAllChannelsTo(mbc)

            d.setLimiterAllChannelsTo(limiter(s.lim))

            // Ganho de entrada: atenuador (+ balanço por canal), mesmas fórmulas do Wavelet.
            val fx = s.fx
            val att = if (fx.attOn) (if (fx.attAuto) pre.autoAttenuation else Units.attenuationDb(fx.att)) else 0f
            val l = att + if (fx.balOn) Units.channelGainDb(fx.left) else 0f
            val r = att + if (fx.balOn) Units.channelGainDb(fx.right) else 0f
            d.setInputGainbyChannel(0, l)
            d.setInputGainbyChannel(1, r)
            if (!d.enabled) d.enabled = true
        }
    }

    private fun limiter(l: Lim): DynamicsProcessing.Limiter {
        val d = Lim()
        fun pv(p: com.sonora.eq.model.P, def: com.sonora.eq.model.P) = if (p.on) p.v else def.v
        return DynamicsProcessing.Limiter(
            true, l.on, 0,
            Units.limAttackMs(pv(l.atk, d.atk)),
            Units.limReleaseMs(pv(l.rel, d.rel)),
            Units.limRatio(pv(l.ratio, d.ratio)),
            Units.limThresholdDb(pv(l.thr, d.thr)),
            Units.postGainDb(pv(l.post, d.post)),
        )
    }

    private fun applyComp(s: AudioSettings, c: Ctx) {
        val k = s.comp
        if (!k.on) { safe { comp?.release() }; comp = null; return }
        if (comp == null) comp = safe { DynamicsProcessing(Int.MAX_VALUE - 1, session, compConfig(c.frameMs)) }
        val d = comp ?: return
        safe {
            val mbc = DynamicsProcessing.Mbc(true, true, 1)
            mbc.setBand(0, DynamicsProcessing.MbcBand(
                true, 20000f,
                if (k.atk.on) k.atk.v else 10f,
                if (k.rel.on) k.rel.v else 120f,
                if (k.ratio.on) k.ratio.v else 1f,
                if (k.thr.on) k.thr.v else 0f,
                6f, -90f, 1f, 0f,
                if (k.gain.on) k.gain.v else 0f,
            ))
            d.setMbcAllChannelsTo(mbc)
            if (!d.enabled) d.enabled = true
        }
    }

    private fun applyClassic(s: AudioSettings) {
        val b = s.bass; val fx = s.fx
        if (b.boostOn) {
            if (boost == null) boost = safe { BassBoost(Int.MAX_VALUE, session) }
            safe { boost?.apply { setStrength((b.boost * 10).toInt().coerceIn(0, 1000).toShort()); enabled = true } }
        } else { safe { boost?.release() }; boost = null }

        if (fx.virtOn) {
            if (virt == null) virt = safe { Virtualizer(Int.MAX_VALUE, session) }
            safe { virt?.apply { setStrength((fx.virt * 10).toInt().coerceIn(0, 1000).toShort()); enabled = true } }
        } else { safe { virt?.release() }; virt = null }

        if (fx.revOn) {
            if (reverb == null) reverb = safe { PresetReverb(Int.MAX_VALUE, session) }
            safe { reverb?.apply { preset = fx.rev.coerceIn(1, 6).toShort(); enabled = true } }
        } else { safe { reverb?.release() }; reverb = null }
    }

    fun release() {
        safe { dp?.release() }; safe { comp?.release() }; safe { boost?.release() }
        safe { virt?.release() }; safe { reverb?.release() }
        dp = null; comp = null; boost = null; virt = null; reverb = null
    }

    private inline fun <T> safe(block: () -> T): T? = try { block() } catch (t: Throwable) {
        Log.w("Sonora", "sessão $session: ${t.message}"); null
    }
}

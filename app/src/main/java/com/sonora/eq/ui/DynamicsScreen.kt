package com.sonora.eq.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.eq.engine.Dsp
import com.sonora.eq.model.AppState
import com.sonora.eq.model.Comp
import com.sonora.eq.model.Lim
import com.sonora.eq.model.P
import com.sonora.eq.model.Presets
import com.sonora.eq.model.Store
import com.sonora.eq.model.Units
import com.sonora.eq.model.compFrom
import com.sonora.eq.model.limFrom
import com.sonora.eq.model.toJson

/** Um fader com valor, unidade, liga/desliga e redefinir próprios. */
class Param(
    val name: String, val min: Float, val max: Float, val step: Float,
    val shown: Float, val on: Boolean, val text: String,
    val change: (Float) -> Unit, val toggle: (Boolean) -> Unit, val reset: () -> Unit,
)

@Composable
fun ParamRow(params: List<Param>, track: Dp, enabled: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        params.forEach { p ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Fader(p.shown, p.min, p.max, p.change, p.text, p.name.uppercase(), track, Modifier.fillMaxWidth(),
                    step = p.step, enabled = enabled && p.on)
                ParamControls(p.on, p.toggle, p.reset, p.name)
            }
        }
    }
}

@Composable
fun ScreenHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = D.screen), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            SquareBtn(Ic.save, action, 40.dp, tint = C.text, bg = C.card, onClick = onAction)
        }
    }
}

@Composable
fun DynamicsScreen(st: AppState) {
    val s = Store.editing(st)
    val c = s.comp
    val l = s.lim
    var dialog by remember { mutableStateOf<String?>(null) }   // "comp" | "lim" | "all"
    var delete by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun setC(f: (Comp) -> Comp) = Store.edit { it.copy(comp = f(it.comp)) }
    fun setL(f: (Lim) -> Lim) = Store.edit { it.copy(lim = f(it.lim)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Dinâmica", "Salvar tudo (salve geral)") { dialog = "all" }

        // ---------------- compressor
        Panel(Modifier.padding(horizontal = D.screen).fillMaxWidth()) {
            SectionHeader("Compressor", "${c.preset} · ${Store.labelOf(st.target, st)}", c.on,
                onToggle = { v -> setC { it.copy(on = v) } },
                onReset = { setC { Presets.compOf("Vocal", it.on) } },
                onSave = { dialog = "comp" })
            val user = Store.sectionNames("comp")
            ChipRow(Presets.comp.keys.toList() + user, c.preset,
                onPick = { n ->
                    if (n in Presets.comp) setC { Presets.compOf(n, it.on) }
                    else Store.sectionJson("comp", n)?.let { o -> setC { compFrom(o, it).copy(on = it.on, preset = n) } }
                },
                onLong = { n -> if (n in user) delete = "comp" to n })
            val d = Comp()
            fun upd(sel: (Comp) -> P, put: (Comp, P) -> Comp) = { f: (P) -> P -> setC { put(it, f(sel(it))).copy(preset = "Personalizado") } }
            val thr = upd({ it.thr }) { x, p -> x.copy(thr = p) }
            val ratio = upd({ it.ratio }) { x, p -> x.copy(ratio = p) }
            val atk = upd({ it.atk }) { x, p -> x.copy(atk = p) }
            val rel = upd({ it.rel }) { x, p -> x.copy(rel = p) }
            val gain = upd({ it.gain }) { x, p -> x.copy(gain = p) }
            ParamRow(listOf(
                Param("Thresh", -60f, 0f, 1f, c.thr.v, c.thr.on, "${Dsp.fmt(c.thr.v, 0)} dB",
                    { v -> thr { it.copy(v = v) } }, { v -> thr { it.copy(on = v) } }, { thr { d.thr } }),
                Param("Ratio", 1f, 20f, 0.5f, c.ratio.v, c.ratio.on, "${Dsp.fmt(c.ratio.v)}:1",
                    { v -> ratio { it.copy(v = v) } }, { v -> ratio { it.copy(on = v) } }, { ratio { d.ratio } }),
                Param("Attack", 1f, 200f, 1f, c.atk.v, c.atk.on, "${Dsp.fmt(c.atk.v, 0)} ms",
                    { v -> atk { it.copy(v = v) } }, { v -> atk { it.copy(on = v) } }, { atk { d.atk } }),
                Param("Release", 10f, 1000f, 10f, c.rel.v, c.rel.on, "${Dsp.fmt(c.rel.v, 0)} ms",
                    { v -> rel { it.copy(v = v) } }, { v -> rel { it.copy(on = v) } }, { rel { d.rel } }),
                Param("Ganho", -12f, 24f, 0.5f, c.gain.v, c.gain.on, "${Dsp.signed(c.gain.v)} dB",
                    { v -> gain { it.copy(v = v) } }, { v -> gain { it.copy(on = v) } }, { gain { d.gain } }),
            ), 136.dp, c.on)
        }

        Spacer(Modifier.height(D.gap))

        // ---------------- limiter (valores e fórmulas do Wavelet)
        Panel(Modifier.padding(horizontal = D.screen).fillMaxWidth()) {
            SectionHeader("Limiter", "${l.preset} · ${Store.labelOf(st.target, st)}", l.on,
                onToggle = { v -> setL { it.copy(on = v) } },
                onReset = { setL { Lim(on = it.on) } },
                onSave = { dialog = "lim" })
            val user = Store.sectionNames("lim")
            ChipRow(listOf("Padrão") + user, l.preset,
                onPick = { n ->
                    if (n == "Padrão") setL { Lim(on = it.on) }
                    else Store.sectionJson("lim", n)?.let { o -> setL { limFrom(o, it).copy(on = it.on, preset = n) } }
                },
                onLong = { n -> if (n in user) delete = "lim" to n })
            val d = Lim()
            fun upd(sel: (Lim) -> P, put: (Lim, P) -> Lim) = { f: (P) -> P -> setL { put(it, f(sel(it))).copy(preset = "Personalizado") } }
            val atk = upd({ it.atk }) { x, p -> x.copy(atk = p) }
            val rel = upd({ it.rel }) { x, p -> x.copy(rel = p) }
            val ratio = upd({ it.ratio }) { x, p -> x.copy(ratio = p) }
            val thr = upd({ it.thr }) { x, p -> x.copy(thr = p) }
            val post = upd({ it.post }) { x, p -> x.copy(post = p) }
            ParamRow(listOf(
                Param("Thresh", -31f, -2f, 1f, Units.limThresholdDb(l.thr.v), l.thr.on, "${Dsp.fmt(Units.limThresholdDb(l.thr.v), 0)} dB",
                    { v -> thr { it.copy(v = -v - 1f) } }, { v -> thr { it.copy(on = v) } }, { thr { d.thr } }),
                Param("Ratio", 0f, 20f, 1f, l.ratio.v, l.ratio.on, "${Dsp.fmt(Units.limRatio(l.ratio.v))}:1",
                    { v -> ratio { it.copy(v = v) } }, { v -> ratio { it.copy(on = v) } }, { ratio { d.ratio } }),
                Param("Attack", 1f, 100f, 1f, l.atk.v, l.atk.on, "${Dsp.fmt(Units.limAttackMs(l.atk.v), 0)} ms",
                    { v -> atk { it.copy(v = v) } }, { v -> atk { it.copy(on = v) } }, { atk { d.atk } }),
                Param("Release", 1f, 100f, 1f, l.rel.v, l.rel.on, "${Dsp.fmt(Units.limReleaseMs(l.rel.v), 0)} ms",
                    { v -> rel { it.copy(v = v) } }, { v -> rel { it.copy(on = v) } }, { rel { d.rel } }),
                Param("Saída", 0f, 100f, 1f, l.post.v, l.post.on, "${Dsp.signed(Units.postGainDb(l.post.v))} dB",
                    { v -> post { it.copy(v = v) } }, { v -> post { it.copy(on = v) } }, { post { d.post } }),
            ), 136.dp, l.on)
        }
        Spacer(Modifier.height(D.gap))
    }

    when (dialog) {
        "all" -> NameDialog("Salvar tudo como perfil", onDismiss = { dialog = null }) { n -> Store.saveProfile(n); dialog = null }
        "comp" -> NameDialog("Salvar compressor", onDismiss = { dialog = null }) { n ->
            Store.savePreset("comp", n, c.copy(preset = n).toJson()); setC { it.copy(preset = n) }; dialog = null
        }
        "lim" -> NameDialog("Salvar limiter", onDismiss = { dialog = null }) { n ->
            Store.savePreset("lim", n, l.copy(preset = n).toJson()); setL { it.copy(preset = n) }; dialog = null
        }
    }
    delete?.let { (sec, n) ->
        ChoiceDialog("Preset \"$n\"", listOf("Excluir preset"), onDismiss = { delete = null }) {
            Store.deletePreset(sec, n); delete = null
        }
    }
}

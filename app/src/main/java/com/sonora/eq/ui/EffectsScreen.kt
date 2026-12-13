@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.sonora.eq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.eq.engine.Dsp
import com.sonora.eq.model.AppState
import com.sonora.eq.model.Bass
import com.sonora.eq.model.Fx
import com.sonora.eq.model.Presets
import com.sonora.eq.model.Store
import com.sonora.eq.model.Units
import com.sonora.eq.model.bassFrom
import com.sonora.eq.model.toJson
import kotlin.math.ln
import kotlin.math.pow

@Composable
fun EffectsScreen(st: AppState) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var saveAll by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Efeitos", "Salvar tudo (salve geral)") { saveAll = true }
        Segmented(listOf("Graves", "Ambiente e nível"), page, { page = it }, modifier = Modifier.padding(horizontal = D.screen))
        Spacer(Modifier.height(D.gap))
        if (page == 0) BassPage(st) else AmbientPage(st)
        Spacer(Modifier.height(D.gap))
    }
    if (saveAll) NameDialog("Salvar tudo como perfil", onDismiss = { saveAll = false }) { n -> Store.saveProfile(n); saveAll = false }
}

// ================================================================= Graves

@Composable
private fun BassPage(st: AppState) {
    val b = Store.editing(st).bass
    var save by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf<String?>(null) }
    fun setB(f: (Bass) -> Bass) = Store.edit { it.copy(bass = f(it.bass)) }
    val d = Bass()

    Panel(Modifier.padding(horizontal = D.screen).fillMaxWidth()) {
        SectionHeader("Ajuste de graves", "${b.preset} · ${Store.labelOf(st.target, st)}", b.on,
            onToggle = { v -> setB { it.copy(on = v) } },
            onReset = { setB { it.copy(type = d.type, cut = d.cut, gain = d.gain, preset = "Padrão") } },
            onSave = { save = true })
        val user = Store.sectionNames("bass")
        if (user.isNotEmpty()) ChipRow(listOf("Padrão") + user, b.preset,
            onPick = { n ->
                if (n == "Padrão") setB { it.copy(type = d.type, cut = d.cut, gain = d.gain, preset = n) }
                else Store.sectionJson("bass", n)?.let { o -> setB { bassFrom(o, it).copy(on = it.on, preset = n) } }
            },
            onLong = { n -> if (n in user) delete = n })
        Segmented(Presets.bassTypeNames, b.type, { t -> setB { it.copy(type = t, preset = "Personalizado") } }, height = 36.dp, fontSize = 11)

        val hz = Units.bassCutoffHz(if (b.cut.on) b.cut.v else d.cut.v)
        val db = if (b.gain.on) Units.postGainDb(b.gain.v) else 0f
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(D.gap)) {
            BassGraph(hz, db, b.type, b.on, Modifier.weight(1f).height(220.dp))
            Row(Modifier.width(140.dp)) {
                ParamRow(listOf(
                    Param("Corte", 0f, 130f, 1f, b.cut.v, b.cut.on, "${Dsp.fmt(Units.bassCutoffHz(b.cut.v), 0)} Hz",
                        { v -> setB { it.copy(cut = it.cut.copy(v = v), preset = "Personalizado") } },
                        { v -> setB { it.copy(cut = it.cut.copy(on = v)) } },
                        { setB { it.copy(cut = d.cut) } }),
                    Param("Ganho", 0f, 100f, 1f, b.gain.v, b.gain.on, "${Dsp.signed(Units.postGainDb(b.gain.v))} dB",
                        { v -> setB { it.copy(gain = it.gain.copy(v = v), preset = "Personalizado") } },
                        { v -> setB { it.copy(gain = it.gain.copy(on = v)) } },
                        { setB { it.copy(gain = d.gain) } }),
                ), 150.dp, b.on)
            }
        }
    }

    Spacer(Modifier.height(D.gap))

    Panel(Modifier.padding(horizontal = D.screen).fillMaxWidth()) {
        SectionHeader("Reforço de graves", null, b.boostOn,
            onToggle = { v -> setB { it.copy(boostOn = v) } },
            onReset = { setB { it.copy(boost = d.boost) } })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(D.gap)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(D.small)) {
                Text("Reforço clássico do Android. Soma por cima do ajuste de graves e do equalizador.",
                    color = C.muted, fontSize = 12.sp, lineHeight = 18.sp)
                listOf("Leve" to 15f, "Médio" to 40f, "Forte" to 70f, "Máximo" to 100f).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(D.small)) {
                        row.forEach { (n, v) ->
                            Chip(n, b.boost == v, { setB { it.copy(boost = v) } }, modifier = Modifier.weight(1f), height = 36.dp)
                        }
                    }
                }
            }
            Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Fader(b.boost, 1f, 100f, { v -> setB { it.copy(boost = v) } }, "${Dsp.fmt(b.boost, 0)}%", "FORÇA", 150.dp,
                    Modifier.fillMaxWidth(), step = 1f, enabled = b.boostOn)
                SquareBtn(Ic.reset, "Redefinir força", 24.dp) { setB { it.copy(boost = d.boost) } }
            }
        }
    }

    if (save) NameDialog("Salvar ajuste de graves", onDismiss = { save = false }) { n ->
        Store.savePreset("bass", n, b.copy(preset = n).toJson()); setB { it.copy(preset = n) }; save = false
    }
    delete?.let { n ->
        ChoiceDialog("Preset \"$n\"", listOf("Excluir preset"), onDismiss = { delete = null }) { Store.deletePreset("bass", n); delete = null }
    }
}

@Composable
private fun BassGraph(hz: Float, db: Float, type: Int, on: Boolean, modifier: Modifier) {
    val accent = LocalTheme.current.accentC
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(C.well).border(1.dp, C.line2, RoundedCornerShape(12.dp))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height; val mid = h / 2
            fun x(f: Float) = (ln(f / 20f) / ln(500f / 20f)) * w
            drawLine(Color(0xFF2A2F37), Offset(0f, mid), Offset(w, mid), 1f)
            val cx = x(hz).coerceIn(0f, w)
            drawLine(accent.copy(alpha = 0.5f), Offset(cx, 0f), Offset(cx, h), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
            val lift = listOf(22f, 8f, 16f)[type.coerceIn(0, 2)] + db * 4f
            val line = Path(); val area = Path()
            for (i in 0..48) {
                val f = 20f * (25f).pow(i / 48f)
                val g = lift / (1f + (f / hz).pow(2))
                val px = x(f); val py = mid - g * (h / 2f) / 40f * 1.6f
                if (i == 0) { line.moveTo(px, py); area.moveTo(px, h); area.lineTo(px, py) } else { line.lineTo(px, py); area.lineTo(px, py) }
            }
            area.lineTo(w, h); area.close()
            val a = if (on) 1f else 0.35f
            drawPath(area, Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f * a), accent.copy(alpha = 0f))))
            drawPath(line, accent.copy(alpha = a), style = Stroke(2.5.dp.toPx()))
        }
        Text("Corte em ${Dsp.fmt(hz, 0)} Hz", color = C.muted, fontSize = 10.sp, modifier = Modifier.padding(10.dp))
        Text("20 Hz", color = C.muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
        Text("500 Hz", color = C.muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp))
    }
}

// ================================================================= Ambiente e nível

@Composable
private fun AmbientPage(st: AppState) {
    val fx = Store.editing(st).fx
    val accent = LocalTheme.current.accentC
    var aeqDialog by remember { mutableStateOf(false) }
    fun setF(f: (Fx) -> Fx) = Store.edit { it.copy(fx = f(it.fx)) }
    val d = Fx()

    Column(Modifier.padding(horizontal = D.screen), verticalArrangement = Arrangement.spacedBy(D.gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(D.gap)) {
            Mini("Loudness", fx.loudOn, { v -> setF { it.copy(loudOn = v) } }, { setF { it.copy(loud = d.loud) } }, Modifier.weight(1f)) {
                MiniFader(fx.loud, -50f, 0f, "${Dsp.fmt(fx.loud, 0)} dB", "Limiar", fx.loudOn) { v -> setF { it.copy(loud = v) } }
            }
            Mini("Espacial", fx.virtOn, { v -> setF { it.copy(virtOn = v) } }, { setF { it.copy(virt = d.virt) } }, Modifier.weight(1f)) {
                MiniFader(fx.virt, 1f, 100f, "${Dsp.fmt(fx.virt, 0)}%", "Força", fx.virtOn) { v -> setF { it.copy(virt = v) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(D.gap)) {
            Mini("Balanço", fx.balOn, { v -> setF { it.copy(balOn = v) } }, { setF { it.copy(left = d.left, right = d.right) } }, Modifier.weight(1f)) {
                MiniFader(fx.left, 1f, 99f, "${Dsp.signed(Units.channelGainDb(fx.left))} dB", "Esq.", fx.balOn) { v -> setF { it.copy(left = v) } }
                MiniFader(fx.right, 1f, 99f, "${Dsp.signed(Units.channelGainDb(fx.right))} dB", "Dir.", fx.balOn) { v -> setF { it.copy(right = v) } }
            }
            Mini("Atenuador", fx.attOn, { v -> setF { it.copy(attOn = v) } }, { setF { it.copy(att = d.att, attAuto = true) } }, Modifier.weight(1f)) {
                MiniFader(fx.att, 1f, 99f, if (fx.attAuto) "Auto" else "${Dsp.signed(Units.attenuationDb(fx.att))} dB", "Nível",
                    fx.attOn && !fx.attAuto) { v -> setF { it.copy(att = v) } }
                Column(Modifier.width(64.dp).height(150.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Checkbox(fx.attAuto, { v -> setF { it.copy(attAuto = v) } },
                        colors = CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = C.muted, checkmarkColor = C.onAccent))
                    Text("AUTO", color = C.sub, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            SectionHeader("Reverberação", null, fx.revOn, { v -> setF { it.copy(revOn = v) } }, { setF { it.copy(rev = d.rev) } }, compact = true)
            Presets.reverbNames.chunked(3).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(D.small)) {
                    row.forEachIndexed { c, n ->
                        val idx = r * 3 + c + 1
                        Chip(n, fx.rev == idx, { setF { it.copy(rev = idx) } }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(C.card)
                .border(1.dp, C.line, RoundedCornerShape(16.dp)).combinedClickable(onClick = { aeqDialog = true })
                .padding(horizontal = D.gap),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(D.gap),
        ) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(C.card2), contentAlignment = Alignment.Center) {
                Icon(Ic.headphones, null, tint = accent, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("AutoEq", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(if (fx.aeq.isEmpty()) "Toque para colar a correção do seu fone" else "${fx.aeqName} · ${fx.aeq.size} pontos",
                    color = C.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PillSwitch(fx.aeqOn, { v -> if (fx.aeq.isNotEmpty()) setF { it.copy(aeqOn = v) } else aeqDialog = true }, "AutoEq ligado")
        }
    }

    if (aeqDialog) AutoEqDialog(fx.aeqName, onDismiss = { aeqDialog = false }) { name, pts ->
        setF { it.copy(aeqName = name, aeq = pts, aeqOn = true) }; aeqDialog = false
    }
}

@Composable
private fun Mini(title: String, on: Boolean, onToggle: (Boolean) -> Unit, onReset: () -> Unit, modifier: Modifier,
                 content: @Composable () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(D.panelRadius)).background(C.card)
            .border(1.dp, C.line, RoundedCornerShape(D.panelRadius)).padding(D.gap),
        verticalArrangement = Arrangement.spacedBy(D.small),
    ) {
        SectionHeader(title, null, on, onToggle, onReset, compact = true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(D.small, Alignment.CenterHorizontally)) { content() }
    }
}

@Composable
private fun MiniFader(v: Float, min: Float, max: Float, text: String, label: String, enabled: Boolean, onChange: (Float) -> Unit) {
    Fader(v, min, max, onChange, text, label.uppercase(), 110.dp, Modifier.width(64.dp), step = 1f, enabled = enabled)
}

/** Cola o texto "GraphicEQ: 20 -1.2; 21 -1.3; ..." do AutoEq (autoeq.app) para o seu fone. */
@Composable
private fun AutoEqDialog(initialName: String, onDismiss: () -> Unit, onConfirm: (String, List<Pair<Float, Float>>) -> Unit) {
    val accent = LocalTheme.current.accentC
    var name by remember { mutableStateOf(initialName) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = C.text, unfocusedTextColor = C.text, focusedBorderColor = accent,
        unfocusedBorderColor = C.line, focusedLabelColor = accent, unfocusedLabelColor = C.muted, cursorColor = accent)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.card, titleContentColor = C.text,
        title = { Text("AutoEq do fone", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(D.small)) {
                Text("No site autoeq.app, escolha o seu fone, selecione o formato \"Wavelet / GraphicEQ\" e cole o texto aqui.",
                    color = C.muted, fontSize = 12.sp)
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Nome do fone") }, singleLine = true, colors = colors)
                OutlinedTextField(text, { text = it }, label = { Text("GraphicEQ: 20 -1.2; 21 -1.3; …") },
                    minLines = 3, maxLines = 6, colors = colors)
                error?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val pts = parseGraphicEq(text)
                if (pts.size < 2) error = "Não encontrei pontos de frequência e ganho no texto."
                else onConfirm(name.ifBlank { "Meu fone" }, pts)
            }) { Text("Aplicar", color = accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = C.muted) } },
    )
}

fun parseGraphicEq(text: String): List<Pair<Float, Float>> {
    val body = text.substringAfter("GraphicEQ:", text)
    return Regex("(\\d+(?:\\.\\d+)?)\\s+(-?\\d+(?:\\.\\d+)?)").findAll(body)
        .mapNotNull { m ->
            val f = m.groupValues[1].toFloatOrNull(); val g = m.groupValues[2].toFloatOrNull()
            if (f != null && g != null && f in 10f..24000f) f to g.coerceIn(-30f, 30f) else null
        }
        .distinctBy { it.first }.sortedBy { it.first }.toList()
}


@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.sonora.eq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.eq.engine.Dsp
import com.sonora.eq.model.AppState
import com.sonora.eq.model.Eq
import com.sonora.eq.model.P
import com.sonora.eq.model.Presets
import com.sonora.eq.model.Store
import com.sonora.eq.service.AudioService
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun EqScreen(st: AppState, goSetup: () -> Unit) {
    val ctx = LocalContext.current
    val theme = LocalTheme.current
    val s = Store.editing(st)
    val eq = s.eq
    var saveAll by remember { mutableStateOf(false) }
    var saveEq by remember { mutableStateOf(false) }
    var deleteName by remember { mutableStateOf<String?>(null) }

    fun setEq(f: (Eq) -> Eq) = Store.edit { it.copy(eq = f(it.eq)) }

    Column(Modifier.fillMaxSize()) {
        // ---------- cabeçalho
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = D.screen), verticalAlignment = Alignment.CenterVertically) {
            Text("Sonora", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(D.small)) {
                SquareBtn(Ic.save, "Salvar tudo (salve geral)", 40.dp, tint = C.text, bg = C.card) { saveAll = true }
                SquareBtn(Ic.power, "Ligar ou desligar o app", 40.dp,
                    tint = if (st.master) theme.accentC else C.muted,
                    border = if (st.master) theme.accentC else C.line, bg = C.card) {
                    val on = !st.master
                    Store.setMaster(on)
                    if (on) AudioService.start(ctx) else AudioService.stop(ctx)
                }
            }
        }

        // ---------- o que está sendo editado: dispositivo · fonte · geral
        val srcKey = Store.sourceOf(st.nowPkg)
        Row(Modifier.fillMaxWidth().padding(horizontal = D.screen), horizontalArrangement = Arrangement.spacedBy(D.small)) {
            TargetCard("Dispositivo", st.deviceName, Ic.headphones, st.target == st.deviceKey, Modifier.weight(1f)) { Store.setTarget(st.deviceKey) }
            TargetCard("Fonte", Store.SOURCES[srcKey] ?: "Outros apps", Ic.music, st.target == srcKey, Modifier.weight(1f)) { Store.setTarget(srcKey) }
            TargetCard("Editando", "Geral", Ic.globe, st.target == Store.GLOBAL, Modifier.weight(0.8f)) { Store.setTarget(Store.GLOBAL) }
        }

        if (st.master && st.sessions == 0 && !st.dumpGranted) {
            Box(
                Modifier.padding(start = D.screen, end = D.screen, top = D.small).fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)).background(C.card2).border(1.dp, theme.accentC.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .combinedClickable(onClick = goSetup).padding(horizontal = D.gap, vertical = 10.dp),
            ) {
                Text("Nenhum app conectado ainda. Toque para liberar a captura de YouTube, Instagram e outros.",
                    color = C.sub, fontSize = 12.sp)
            }
        }

        // ---------- equalizador
        Panel(Modifier.padding(start = D.screen, end = D.screen, top = D.gap, bottom = D.gap).fillMaxWidth().weight(1f)) {
            SectionHeader("Equalizador", "${eq.preset} · ${Store.labelOf(st.target, st)}", eq.on,
                onToggle = { v -> setEq { it.copy(on = v) } },
                onReset = { setEq { Eq(on = it.on) } },
                onSave = { saveEq = true })

            val user = Store.sectionNames("eq")
            ChipRow(Presets.eq.keys.toList() + user, eq.preset,
                onPick = { n ->
                    val builtIn = Presets.eq[n]
                    if (builtIn != null) setEq { it.copy(g = builtIn, preset = n, bOn = List(Dsp.EQ_BANDS) { true }) }
                    else Store.sectionJson("eq", n)?.let { o -> setEq { com.sonora.eq.model.eqFrom(o, it).copy(on = it.on, preset = n) } }
                },
                onLong = { n -> if (n in user) deleteName = n })

            EqGraph(eq, Modifier.fillMaxWidth().height(104.dp))

            // faders: pré-amp + 10 bandas, cada um com liga/desliga e redefinir
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val track = (maxHeight - 14.dp - 6.dp - 6.dp - 14.dp - 6.dp - 54.dp).coerceAtLeast(120.dp)
                Row(Modifier.fillMaxSize()) {
                    EqColumn("PRÉ", eq.pre.v, eq.pre.on, track, accentLabel = true,
                        onChange = { v -> setEq { it.copy(pre = it.pre.copy(v = v), preset = "Personalizado") } },
                        onToggle = { v -> setEq { it.copy(pre = it.pre.copy(on = v)) } },
                        onReset = { setEq { it.copy(pre = P(0f)) } }, modifier = Modifier.weight(1f))
                    Box(Modifier.width(1.dp).fillMaxHeight().background(C.line))
                    for (i in 0 until Dsp.EQ_BANDS) {
                        EqColumn(Dsp.EQ_LABELS[i], eq.g[i], eq.bOn[i], track,
                            onChange = { v -> setEq { e -> e.copy(g = e.g.toMutableList().also { it[i] = v }, preset = "Personalizado") } },
                            onToggle = { v -> setEq { e -> e.copy(bOn = e.bOn.toMutableList().also { it[i] = v }) } },
                            onReset = { setEq { e -> e.copy(g = e.g.toMutableList().also { it[i] = 0f }, bOn = e.bOn.toMutableList().also { it[i] = true }) } },
                            modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (saveAll) NameDialog("Salvar tudo como perfil", onDismiss = { saveAll = false }) { n ->
        Store.saveProfile(n); saveAll = false
    }
    if (saveEq) NameDialog("Salvar equalizador", initial = if (eq.preset in Presets.eq) "" else eq.preset,
        onDismiss = { saveEq = false }) { n ->
        Store.savePreset("eq", n, eq.copy(preset = n).toJsonCompat()); setEq { it.copy(preset = n) }; saveEq = false
    }
    deleteName?.let { n ->
        ChoiceDialog("Preset \"$n\"", listOf("Excluir preset"), onDismiss = { deleteName = null }) {
            Store.deletePreset("eq", n); deleteName = null
        }
    }
}

private fun Eq.toJsonCompat(): JSONObject = JSONObject().put("on", on)
    .put("pre", JSONObject().put("v", pre.v.toDouble()).put("on", pre.on))
    .put("g", JSONArray(g.map { it.toDouble() })).put("preset", preset).put("bOn", JSONArray(bOn))

@Composable
private fun EqColumn(label: String, v: Float, on: Boolean, track: androidx.compose.ui.unit.Dp,
                     onChange: (Float) -> Unit, onToggle: (Boolean) -> Unit, onReset: () -> Unit,
                     modifier: Modifier = Modifier, accentLabel: Boolean = false) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Fader(v, -Dsp.EQ_MAX, Dsp.EQ_MAX, onChange, Dsp.signed(v), label, track, Modifier.fillMaxWidth(),
            step = 0.1f, fromZero = true, enabled = on,
            labelColor = if (accentLabel) LocalTheme.current.accentC else C.muted, labelBold = accentLabel)
        ParamControls(on, onToggle, onReset, if (label == "PRÉ") "pré-amplificação" else "banda $label", stacked = true)
    }
}

@Composable
private fun TargetCard(caption: String, value: String, icon: ImageVector, selected: Boolean,
                       modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = LocalTheme.current.accentC
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).background(C.card)
            .border(1.dp, if (selected) accent else C.line, RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick)
            .semantics { role = Role.Tab; this.selected = selected; contentDescription = "$caption: $value" }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = if (selected) accent else C.muted, modifier = Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(caption.uppercase(), color = C.muted, fontSize = 9.sp, letterSpacing = 0.8.sp, maxLines = 1)
            Text(value, color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun EqGraph(eq: Eq, modifier: Modifier = Modifier) {
    val accent = LocalTheme.current.accentC
    val curve = remember(eq.g, eq.bOn, eq.pre) { Dsp.displayCurve(eq.gains(), if (eq.pre.on) eq.pre.v else 0f, 96) }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(C.well).border(1.dp, C.line2, RoundedCornerShape(12.dp))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height; val mid = h / 2
            fun y(db: Float) = mid - db.coerceIn(-10f, 10f) * (h * 0.44f / 9f)
            listOf(-7.5f, -5f, -2.5f, 2.5f, 5f, 7.5f).forEach { db -> drawLine(Color(0xFF1C2027), Offset(0f, y(db)), Offset(w, y(db)), 1f) }
            drawLine(Color(0xFF2A2F37), Offset(0f, mid), Offset(w, mid), 1f)
            val line = Path(); val area = Path()
            curve.forEachIndexed { i, db ->
                val x = w * i / (curve.size - 1); val yy = y(db)
                if (i == 0) { line.moveTo(x, yy); area.moveTo(x, h); area.lineTo(x, yy) } else { line.lineTo(x, yy); area.lineTo(x, yy) }
            }
            area.lineTo(w, h); area.close()
            val a = if (eq.on) 1f else 0.35f
            drawPath(area, Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f * a), accent.copy(alpha = 0f))))
            drawPath(line, accent.copy(alpha = a), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        Spacer(Modifier.size(0.dp))
    }
}

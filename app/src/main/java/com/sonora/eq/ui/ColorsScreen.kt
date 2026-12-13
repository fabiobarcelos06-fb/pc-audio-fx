@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.sonora.eq.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.eq.model.AppState
import com.sonora.eq.model.Store
import com.sonora.eq.model.ThemeCfg

private data class ThemePreset(val name: String, val accent: Long, val bg: Long)

private val THEMES = listOf(
    ThemePreset("Oceano", 0xFF4FC3F7, 0xFF0B0D10), ThemePreset("Âmbar", 0xFFFF9F1C, 0xFF0D0B09),
    ThemePreset("Violeta", 0xFFB388FF, 0xFF0C0B10), ThemePreset("Menta", 0xFF3DDC97, 0xFF090D0B),
    ThemePreset("Rubi", 0xFFFF5C7A, 0xFF0F0A0B), ThemePreset("Mono", 0xFFE8EAED, 0xFF0A0A0A),
    ThemePreset("Ouro", 0xFFFFD43B, 0xFF0D0C08), ThemePreset("Royal", 0xFF5B8CFF, 0xFF0A0C14),
    ThemePreset("Coral", 0xFFFF7F50, 0xFF100B0A),
)
private val ACCENTS = listOf(0xFF4FC3F7, 0xFF2F7BFF, 0xFF5B8CFF, 0xFFB388FF, 0xFFE040FB, 0xFFFF5C7A, 0xFFFF7F50,
    0xFFFF9F1C, 0xFFFFD43B, 0xFFC6FF00, 0xFF3DDC97, 0xFF1DE9B6, 0xFFE8EAED)
private val CAPLINES = listOf(0xFFF2F3F5, 0xFF4FC3F7, 0xFFFF9F1C, 0xFFFF5C7A, 0xFF3DDC97, 0xFFFFD43B, 0xFFB388FF, 0xFF000000)
private val BGS = listOf(0xFF0B0D10, 0xFF000000, 0xFF111318, 0xFF0D1220, 0xFF14100C, 0xFF0E1410, 0xFF16121C, 0xFF1A1A1A)

@Composable
fun ColorsScreen(st: AppState) {
    val t = st.theme
    fun set(f: (ThemeCfg) -> ThemeCfg) = Store.setTheme(f(t))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Cores e ajustes")
        Column(Modifier.padding(horizontal = D.screen), verticalArrangement = Arrangement.spacedBy(D.small)) {
            // prévia
            Row(
                Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(D.panelRadius)).background(C.card)
                    .border(1.dp, C.line, RoundedCornerShape(D.panelRadius)).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val accent = t.accentC
                Canvas(Modifier.weight(1f).height(88.dp)) {
                    val w = size.width; val h = size.height
                    drawLine(Color(0xFF2A2F37), Offset(0f, h / 2), Offset(w, h / 2), 1f)
                    val p = Path().apply {
                        moveTo(0f, h * .34f); cubicTo(w * .15f, h * .25f, w * .25f, h * .3f, w * .36f, h * .5f)
                        cubicTo(w * .5f, h * .8f, w * .62f, h * .8f, w * .72f, h * .6f)
                        cubicTo(w * .82f, h * .3f, w * .92f, h * .28f, w, h * .27f)
                    }
                    val a = Path().apply { addPath(p); lineTo(w, h); lineTo(0f, h); close() }
                    drawPath(a, Brush.verticalGradient(listOf(accent.copy(alpha = .45f), accent.copy(alpha = 0f))))
                    drawPath(p, accent, style = Stroke(2.5.dp.toPx()))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(6f, -3f, 10f).forEach { v ->
                        Fader(v, -15f, 15f, {}, "", "", 64.dp, Modifier.width(30.dp), fromZero = true)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Caption("Temas prontos")
            THEMES.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(D.small)) {
                    row.forEach { th ->
                        val sel = t.theme == th.name
                        Row(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp)).background(C.card)
                                .border(if (sel) 2.dp else 1.dp, if (sel) Color(th.accent) else C.line, RoundedCornerShape(12.dp))
                                .combinedClickable(onClick = { set { it.copy(accent = th.accent, bg = th.bg, theme = th.name) } })
                                .semantics { role = Role.RadioButton; selected = sel }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.size(20.dp).clip(CircleShape).background(Color(th.accent)))
                            Text(th.name, color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Caption("Personalizar")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(D.panelRadius)).background(C.card)
                .border(1.dp, C.line, RoundedCornerShape(D.panelRadius))) {
                SwatchRow("Destaque", ACCENTS, t.accent) { c -> set { it.copy(accent = c, theme = "") } }
                HorizontalDivider(color = C.line2)
                Column(Modifier.fillMaxWidth().padding(horizontal = D.gap, vertical = 8.dp)) {
                    Text("Destaque livre (matiz)", color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    val hsv = FloatArray(3); android.graphics.Color.colorToHSV(Color(t.accent).toArgb(), hsv)
                    Slider(hsv[0], { h ->
                        val c = android.graphics.Color.HSVToColor(floatArrayOf(h, 0.68f, 1f)).toLong() and 0xFFFFFFFFL
                        set { it.copy(accent = c, theme = "") }
                    }, valueRange = 0f..360f,
                        colors = SliderDefaults.colors(thumbColor = t.accentC, activeTrackColor = t.accentC, inactiveTrackColor = C.off))
                }
                HorizontalDivider(color = C.line2)
                SwatchRow("Linha do fader", CAPLINES, t.capLine) { c -> set { it.copy(capLine = c) } }
                HorizontalDivider(color = C.line2)
                SwatchRow("Fundo", BGS, t.bg) { c -> set { it.copy(bg = c, theme = "") } }
            }

            Spacer(Modifier.height(4.dp))
            Caption("Tampa do fader")
            Segmented(listOf("Clássica", "Alumínio", "Preta"), t.cap, { i -> set { it.copy(cap = i) } })

            Spacer(Modifier.height(4.dp))
            SetupSection(st)
            Spacer(Modifier.height(D.gap))
        }
    }
}

@Composable
private fun SwatchRow(label: String, colors: List<Long>, current: Long, onPick: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = D.gap), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(96.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(colors) { c ->
                val sel = c == current
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(Color(c))
                        .border(2.dp, if (sel) Color.White else C.line, CircleShape)
                        .combinedClickable(onClick = { onPick(c) })
                        .semantics { role = Role.RadioButton; selected = sel; contentDescription = "Cor" }
                )
            }
        }
    }
}

// ---------------------------------------------------------------- ajustes de captura

@Composable
private fun SetupSection(st: AppState) {
    val ctx = LocalContext.current
    val accent = LocalTheme.current.accentC
    val cmd = "pm grant ${ctx.packageName} android.permission.DUMP"
    Caption("Captura de áudio", end = "${st.sessions} sessão(ões) ativa(s)")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(D.panelRadius)).background(C.card)
        .border(1.dp, C.line, RoundedCornerShape(D.panelRadius))) {

        SetupRow("Acesso a notificações", if (st.listenerOn) "Ativo — detecta o app que está tocando" else "Necessário para detectar a fonte de áudio",
            ok = st.listenerOn, action = "Abrir") {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        HorizontalDivider(color = C.line2)

        Column(Modifier.fillMaxWidth().padding(D.gap), verticalArrangement = Arrangement.spacedBy(D.small)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Modo legado (todos os apps)", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (st.dumpGranted) "Permissão liberada — YouTube, Instagram e outros" else "Falta liberar a permissão (uma vez só)",
                        color = if (st.dumpGranted) accent else C.muted, fontSize = 11.sp)
                }
                PillSwitch(st.legacy, { Store.setLegacy(it) }, "Modo legado")
            }
            if (!st.dumpGranted) {
                Text("Sem computador: instale o Shizuku (Play Store), ative pela Depuração sem fio e rode este comando no terminal dele (rish) ou no app LADB. Com PC: adb shell + o comando.",
                    color = C.muted, fontSize = 11.sp, lineHeight = 16.sp)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.well)
                        .border(1.dp, C.line2, RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = {
                            ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("comando", cmd))
                            Toast.makeText(ctx, "Comando copiado", Toast.LENGTH_SHORT).show()
                        }).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(cmd, color = C.text, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Icon(Ic.copy, "Copiar comando", tint = accent, modifier = Modifier.size(16.dp))
                }
            }
        }
        HorizontalDivider(color = C.line2)

        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = D.gap), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sessão global (experimental)", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Tenta aplicar na saída geral. Funciona em alguns aparelhos.", color = C.muted, fontSize = 11.sp)
            }
            PillSwitch(st.session0, { Store.setSession0(it) }, "Sessão global")
        }
        HorizontalDivider(color = C.line2)

        Column(Modifier.fillMaxWidth().padding(D.gap), verticalArrangement = Arrangement.spacedBy(D.small)) {
            Text("Tamanho do buffer", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Maior = mais estável, menor = menos atraso (padrão do Wavelet: 4096).", color = C.muted, fontSize = 11.sp)
            val opts = listOf(1, 2, 4, 8)
            Segmented(opts.map { "${it * 1024}" }, opts.indexOf(st.buffer).coerceAtLeast(0), { Store.setBuffer(opts[it]) }, height = 36.dp, fontSize = 11)
        }
    }
}

@Composable
private fun SetupRow(title: String, sub: String, ok: Boolean, action: String, onAction: () -> Unit) {
    val accent = LocalTheme.current.accentC
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = D.gap), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(D.gap)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok) accent else C.dotOff))
        Column(Modifier.weight(1f)) {
            Text(title, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = C.muted, fontSize = 11.sp)
        }
        Chip(action, false, onAction)
    }
}

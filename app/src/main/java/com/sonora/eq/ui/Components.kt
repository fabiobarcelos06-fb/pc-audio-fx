@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.sonora.eq.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.eq.model.ThemeCfg
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- cores e medidas padronizadas

object C {
    val card = Color(0xFF14171C)
    val card2 = Color(0xFF1B1F26)
    val well = Color(0xFF0E1014)
    val line = Color(0xFF262B33)
    val line2 = Color(0xFF20242B)
    val chipLine = Color(0xFF2A2F37)
    val text = Color(0xFFE8EAED)
    val sub = Color(0xFFC3C8D0)
    val muted = Color(0xFF8B93A1)
    val off = Color(0xFF3A3F48)
    val dotOff = Color(0xFF5A606B)
    val onAccent = Color(0xFF0B0D10)
}

/** Grade de 4 dp: margens 16 · espaços 12/8 · cantos 16/12/10 · alturas 26/32/40/44/56 */
object D {
    val screen = 16.dp
    val gap = 12.dp
    val small = 8.dp
    val panelRadius = 16.dp
}

val LocalTheme = compositionLocalOf { ThemeCfg() }

val ThemeCfg.accentC get() = Color(accent)
val ThemeCfg.capLineC get() = Color(capLine)
val ThemeCfg.bgC get() = Color(bg)

// ---------------------------------------------------------------- ícones (traço 2 px, 24×24)

private fun icon(name: String, vararg strokes: String, fills: List<String> = emptyList()): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        strokes.forEach {
            addPath(addPathNodes(it), stroke = SolidColor(Color.White), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        fills.forEach { addPath(addPathNodes(it), fill = SolidColor(Color.White)) }
    }.build()

object Ic {
    val reset = icon("reset", "M3 12a9 9 0 1 0 3-6.7L3 8", "M3 3v5h5")
    val save = icon("save", "M5 3h11l3 3v15H5z", "M8 21v-7h8v7", "M8 3v5h7")
    val power = icon("power", "M12 3v9", "M6.3 6.3a8 8 0 1 0 11.4 0")
    val plus = icon("plus", "M12 5v14", "M5 12h14")
    val headphones = icon("hp", "M4 14v-2a8 8 0 0 1 16 0v2", "M3 14h5v7H3z", "M16 14h5v7h-5z")
    val music = icon("music", "M9 18V5l11-2v13", "M9 18a3 3 0 1 1-3-3 3 3 0 0 1 3 3", "M20 16a3 3 0 1 1-3-3 3 3 0 0 1 3 3")
    val globe = icon("globe", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18", "M3 12h18", "M12 3c3 3 3 15 0 18", "M12 3c-3 3-3 15 0 18")
    val eq = icon("eq", "M6 4v16", "M12 4v16", "M18 4v16", fills = listOf("M4 13h4v3H4z", "M10 7h4v3h-4z", "M16 11h4v3h-4z"))
    val dyn = icon("dyn", "M3 20L10 13L21 9", "M3 4h18")
    val fx = icon("fx", "M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16", "M12 12L16 8")
    val list = icon("list", "M4 4h16v16H4z", "M8 9h8", "M8 13h8", "M8 17h5")
    val palette = icon("palette", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18",
        fills = listOf("M7 10a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0z", "M10.5 7.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0z", "M14 10a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0z"))
    val car = icon("car", "M5 16h14", "M6 16l2-6h8l2 6", "M7 19v-3", "M17 19v-3")
    val speaker = icon("speaker", "M11 5L6 9H3v6h3l5 4z", "M16 9a4 4 0 0 1 0 6")
    val play = icon("play", "M8 5v14l11-7z")
    val social = icon("social", "M4 6h16v10H8l-4 4z")
    val apps = icon("apps", "M4 4h7v7H4z", "M13 4h7v7h-7z", "M4 13h7v7H4z", "M13 13h7v7h-7z")
    val chevron = icon("chev", "M9 6l6 6-6 6")
    val trash = icon("trash", "M4 7h16", "M9 7V4h6v3", "M6 7l1 13h10l1-13")
    val edit = icon("edit", "M4 20h4L19 9l-4-4L4 16z")
    val copy = icon("copy", "M8 8h12v12H8z", "M4 16V4h12")
}

// ---------------------------------------------------------------- blocos

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(D.panelRadius))
            .background(C.card)
            .border(1.dp, C.line, RoundedCornerShape(D.panelRadius))
            .padding(D.gap),
        verticalArrangement = Arrangement.spacedBy(D.gap),
        content = content,
    )
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = C.muted, end: String? = null) {
    Row(modifier.fillMaxWidth().height(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
        if (end != null) Text(end.uppercase(), color = LocalTheme.current.accentC, fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
    }
}

@Composable
fun PillSwitch(checked: Boolean, onChange: (Boolean) -> Unit, desc: String, small: Boolean = false) {
    val accent = LocalTheme.current.accentC
    val w = if (small) 32.dp else 44.dp
    val h = if (small) 20.dp else 26.dp
    val thumb = if (small) 16.dp else 20.dp
    Box(
        Modifier
            .size(w, h)
            .clip(RoundedCornerShape(h / 2))
            .background(if (checked) accent else C.off)
            .combinedClickable(onClick = { onChange(!checked) })
            .semantics {
                role = Role.Switch; contentDescription = desc
                stateDescription = if (checked) "ligado" else "desligado"
            }
            .padding((h - thumb) / 2),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(thumb).clip(CircleShape).background(Color(0xFFF5F6F7))) }
}

@Composable
fun SquareBtn(icon: ImageVector, desc: String, size: Dp = 32.dp, tint: Color = C.sub,
              border: Color = C.line, bg: Color = C.card2, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(bg)
            .border(1.dp, border, RoundedCornerShape(size * 0.3f))
            .combinedClickable(onClick = onClick)
            .semantics { contentDescription = desc; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.47f)) }
}


@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
         modifier: Modifier = Modifier, height: Dp = 30.dp) {
    val accent = LocalTheme.current.accentC
    Box(
        modifier.height(height).clip(RoundedCornerShape(height / 2))
            .background(if (selected) accent else C.card2)
            .border(1.dp, if (selected) accent else C.chipLine, RoundedCornerShape(height / 2))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) C.onAccent else C.sub, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun ChipRow(names: List<String>, selected: String, onPick: (String) -> Unit, onLong: ((String) -> Unit)? = null) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(D.small), contentPadding = PaddingValues(0.dp)) {
        items(names) { n ->
            Chip(n, n == selected, { onPick(n) }, onLong?.let { f -> { f(n) } })
        }
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, height: Dp = 40.dp,
              modifier: Modifier = Modifier, fontSize: Int = 12) {
    val accent = LocalTheme.current.accentC
    Row(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(12.dp)).background(C.card)
            .border(1.dp, C.line, RoundedCornerShape(12.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier.weight(1f).fillMaxWidth().height(height - 8.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (sel) accent else Color.Transparent)
                    .combinedClickable(onClick = { onSelect(i) })
                    .semantics { role = Role.Tab },
                contentAlignment = Alignment.Center,
            ) {
                Text(o, color = if (sel) C.onAccent else C.sub, fontSize = fontSize.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Cabeçalho padrão de cada bloco: ponto de estado, título, subtítulo, redefinir, salvar e liga/desliga. */
@Composable
fun SectionHeader(title: String, sub: String?, on: Boolean, onToggle: (Boolean) -> Unit,
                  onReset: () -> Unit, onSave: (() -> Unit)? = null, compact: Boolean = false) {
    val accent = LocalTheme.current.accentC
    Row(Modifier.fillMaxWidth().height(if (compact) 28.dp else 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (compact) 6.dp else 8.dp).clip(CircleShape).background(if (on) accent else C.dotOff))
            Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
            Text(title, color = C.text, fontSize = if (compact) 13.sp else 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(3f, fill = false))
            if (sub != null) {
                Text("  ·  $sub", color = C.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
            }
        }
        Spacer(Modifier.width(if (compact) 4.dp else 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SquareBtn(Ic.reset, "Redefinir $title", if (compact) 28.dp else 32.dp, onClick = onReset)
            if (onSave != null) SquareBtn(Ic.save, "Salvar $title", if (compact) 28.dp else 32.dp, onClick = onSave)
            PillSwitch(on, onToggle, "$title ligado", small = compact)
        }
    }
}

// ---------------------------------------------------------------- fader com tampa de mesa de som

private val CAPS = listOf(
    listOf(Color(0xFF5C5F64), Color(0xFF3A3D42), Color(0xFF232528), Color(0xFF18191B)) to (Color(0xFF141516) to Color(0xFF3E4146)),
    listOf(Color(0xFFD9DCE0), Color(0xFFB5B9BF), Color(0xFF8E9298), Color(0xFF6E7277)) to (Color(0xFF7B7F85) to Color(0xFFC9CCD1)),
    listOf(Color(0xFF2A2B2E), Color(0xFF1C1D1F), Color(0xFF151618), Color(0xFF0B0B0C)) to (Color(0xFF060607) to Color(0xFF202124)),
)

/**
 * Fader vertical. Tocar na tampa e arrastar move de forma relativa; tocar no trilho pula para o ponto.
 * [fromZero] pinta o trilho a partir do 0 (EQ); senão, de baixo.
 */
@Composable
fun Fader(
    value: Float, min: Float, max: Float, onChange: (Float) -> Unit,
    valueText: String, label: String, trackHeight: Dp,
    modifier: Modifier = Modifier, step: Float = 0f, fromZero: Boolean = false, enabled: Boolean = true,
    labelColor: Color = C.sub, labelBold: Boolean = true,
) {
    val theme = LocalTheme.current
    val accent = theme.accentC
    val capLine = theme.capLineC
    val cap = CAPS[theme.cap.coerceIn(0, 2)]
    val change by rememberUpdatedState(onChange)
    val cur by rememberUpdatedState(value)

    fun quantize(v: Float): Float {
        val c = v.coerceIn(min, max)
        return if (step > 0f) ((c - min) / step).roundToInt() * step + min else c
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(valueText, color = if (enabled) C.text else C.dotOff, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, modifier = Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .alpha(if (enabled) 1f else 0.35f)
                .semantics {
                    contentDescription = label
                    stateDescription = valueText
                    progressBarRangeInfo = ProgressBarRangeInfo(value, min..max)
                    setProgress { t -> change(quantize(t)); true }
                }
                .pointerInput(min, max, step) {
                    val pad = 20.dp.toPx()
                    val span = size.height - 2 * pad
                    fun yOf(v: Float) = size.height - pad - (v - min) / (max - min) * span
                    fun vOf(y: Float) = min + (size.height - pad - y) / span * (max - min)
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val capY = yOf(cur)
                        val grab = if (abs(down.position.y - capY) <= 24.dp.toPx()) capY - down.position.y else 0f
                        change(quantize(vOf(down.position.y + grab)))
                        down.consume()
                        drag(down.id) { c ->
                            change(quantize(vOf(c.position.y + grab)))
                            c.consume()
                        }
                    }
                }
                .drawBehind {
                    val pad = 20.dp.toPx()
                    val cx = size.width / 2
                    val top = pad; val bottom = size.height - pad
                    val frac = ((value - min) / (max - min)).coerceIn(0f, 1f)
                    val y = bottom - frac * (bottom - top)
                    val rodW = 4.dp.toPx()
                    // trilho
                    drawRoundRect(Color(0xFF07080A), Offset(cx - rodW / 2, top), Size(rodW, bottom - top), CornerRadius(rodW / 2))
                    drawRoundRect(C.chipLine, Offset(cx - rodW / 2, top), Size(rodW, bottom - top), CornerRadius(rodW / 2), style = Stroke(1f))
                    // marcas da escala
                    val tick = 5.dp.toPx(); val gapT = 8.dp.toPx()
                    if (size.width >= 44.dp.toPx()) for (k in 0..10) {
                        val ty = top + (bottom - top) * k / 10f
                        val w = if (k % 5 == 0) tick * 1.6f else tick
                        drawLine(Color(0xFF2E333B), Offset(cx - gapT - w, ty), Offset(cx - gapT, ty), 1.dp.toPx())
                        drawLine(Color(0xFF2E333B), Offset(cx + gapT, ty), Offset(cx + gapT + w, ty), 1.dp.toPx())
                    }
                    // preenchimento
                    val zy = if (fromZero && min < 0f && max > 0f) bottom - (0f - min) / (max - min) * (bottom - top) else bottom
                    drawRoundRect(accent, Offset(cx - rodW / 2, minOf(y, zy)), Size(rodW, abs(y - zy)), CornerRadius(rodW / 2))
                    // tampa
                    val cw = 24.dp.toPx(); val ch = 40.dp.toPx()
                    val cl = cx - cw / 2; val ct = y - ch / 2
                    val r = CornerRadius(4.dp.toPx())
                    drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(cl, ct + 4.dp.toPx()), Size(cw, ch), r)
                    drawRoundRect(
                        Brush.verticalGradient(0f to cap.first[0], 0.18f to cap.first[1], 0.82f to cap.first[2], 1f to cap.first[3],
                            startY = ct, endY = ct + ch),
                        Offset(cl, ct), Size(cw, ch), r)
                    drawLine(Color.White.copy(alpha = 0.18f), Offset(cl + r.x, ct + 0.5f), Offset(cl + cw - r.x, ct + 0.5f), 1f)
                    val gTop = ct + 8.dp.toPx(); val gH = 24.dp.toPx(); val stripe = 2.dp.toPx()
                    var gy = gTop; var dark = true
                    while (gy < gTop + gH - 0.5f) {
                        drawRect(if (dark) cap.second.first else cap.second.second, Offset(cl + 2.dp.toPx(), gy),
                            Size(cw - 4.dp.toPx(), minOf(stripe, gTop + gH - gy)))
                        gy += stripe; dark = !dark
                    }
                    drawRect(capLine, Offset(cl, ct + 19.dp.toPx()), Size(cw, 2.dp.toPx()))
                }
        )
        Text(label, color = labelColor, fontSize = 10.sp, fontWeight = if (labelBold) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, letterSpacing = 0.4.sp, modifier = Modifier.height(14.dp))
    }
}

/** Linha com chave liga/desliga e botão de redefinir para baixo de um fader. */
@Composable
fun ParamControls(on: Boolean, onToggle: (Boolean) -> Unit, onReset: () -> Unit, name: String, stacked: Boolean = false) {
    if (stacked) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DotToggle(on, onToggle, name)
            SquareBtn(Ic.reset, "Redefinir $name", 24.dp, onClick = onReset)
        }
    } else {
        Row(Modifier.height(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PillSwitch(on, onToggle, "Ligar $name", small = true)
            SquareBtn(Ic.reset, "Redefinir $name", 24.dp, onClick = onReset)
        }
    }
}

/** Liga/desliga compacto (24 dp) para colunas estreitas, como as bandas do EQ. */
@Composable
fun DotToggle(on: Boolean, onToggle: (Boolean) -> Unit, name: String) {
    val accent = LocalTheme.current.accentC
    Box(
        Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(C.card2)
            .border(1.dp, if (on) accent else C.line, RoundedCornerShape(8.dp))
            .combinedClickable(onClick = { onToggle(!on) })
            .semantics { role = Role.Switch; contentDescription = "Ligar $name"; stateDescription = if (on) "ligado" else "desligado" },
        contentAlignment = Alignment.Center,
    ) { Icon(Ic.power, null, tint = if (on) accent else C.dotOff, modifier = Modifier.size(12.dp)) }
}

// ---------------------------------------------------------------- diálogos

@Composable
fun NameDialog(title: String, initial: String = "", confirm: String = "Salvar",
               onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val accent = LocalTheme.current.accentC
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.card,
        titleContentColor = C.text,
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                label = { Text("Nome") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = C.text, unfocusedTextColor = C.text, focusedBorderColor = accent,
                    unfocusedBorderColor = C.line, focusedLabelColor = accent, unfocusedLabelColor = C.muted, cursorColor = accent),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name.trim()) }) { Text(confirm, color = accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = C.muted) } },
    )
}

@Composable
fun ChoiceDialog(title: String, options: List<String>, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.card,
        titleContentColor = C.text,
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(D.small)) {
                options.forEachIndexed { i, o ->
                    Box(
                        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(C.card2)
                            .border(1.dp, C.line, RoundedCornerShape(12.dp))
                            .combinedClickable(onClick = { onPick(i) }).padding(horizontal = D.gap),
                        contentAlignment = Alignment.CenterStart,
                    ) { Text(o, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar", color = C.muted) } },
    )
}

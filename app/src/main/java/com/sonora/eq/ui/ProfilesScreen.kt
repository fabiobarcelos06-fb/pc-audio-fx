@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.sonora.eq.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.eq.model.AppState
import com.sonora.eq.model.AudioSettings
import com.sonora.eq.model.Store

private fun summary(s: AudioSettings): String = buildList {
    if (s.eq.on) add("EQ"); if (s.comp.on) add("Comp"); if (s.lim.on) add("Limiter")
    if (s.bass.on || s.bass.boostOn) add("Graves")
    if (s.fx.loudOn || s.fx.virtOn || s.fx.balOn || s.fx.attOn || s.fx.revOn || s.fx.aeqOn) add("Efeitos")
}.ifEmpty { listOf("Tudo desligado") }.joinToString(" · ")

@Composable
fun ProfilesScreen(st: AppState, goEq: () -> Unit) {
    val accent = LocalTheme.current.accentC
    var newProfile by remember { mutableStateOf(false) }
    var profileMenu by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf<String?>(null) }
    var assignKey by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = D.screen), verticalAlignment = Alignment.CenterVertically) {
            Text("Perfis", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Row(
                Modifier.height(40.dp).clip(RoundedCornerShape(12.dp)).background(accent)
                    .combinedClickable(onClick = { newProfile = true }).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Ic.plus, null, tint = C.onAccent, modifier = Modifier.size(16.dp))
                Text("Novo perfil", color = C.onAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Column(Modifier.padding(horizontal = D.screen), verticalArrangement = Arrangement.spacedBy(D.small)) {
            Spacer(Modifier.height(4.dp))
            Caption("Perfis salvos", end = "Editando: ${Store.labelOf(st.target, st)}")
            if (st.profiles.isEmpty()) {
                Text("Nenhum perfil ainda. Ajuste o som e toque em \"Novo perfil\" (ou no botão de salvar) para guardar tudo com um nome.",
                    color = C.muted, fontSize = 12.sp, lineHeight = 18.sp)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(D.small)) {
                    items(st.profiles.keys.toList()) { n ->
                        val current = st.slots[st.target]?.label?.removeSuffix(" *") == n
                        Column(
                            Modifier.height(56.dp).widthIn(min = 104.dp).clip(RoundedCornerShape(12.dp)).background(C.card)
                                .border(1.dp, if (current) accent else C.line, RoundedCornerShape(12.dp))
                                .combinedClickable(onClick = { Store.loadProfile(n) }, onLongClick = { profileMenu = n })
                                .padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        ) {
                            Text(n, color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(summary(st.profiles.getValue(n)), color = C.muted, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
                Text("Toque para carregar no item em edição · segure para renomear ou excluir", color = C.muted, fontSize = 11.sp)
            }

            Spacer(Modifier.height(4.dp))
            Caption("Quando os dois coincidirem, usar")
            Segmented(listOf("Perfil da fonte", "Perfil do dispositivo"), if (st.prioritySource) 0 else 1,
                { Store.setPrioritySource(it == 0) })

            Spacer(Modifier.height(4.dp))
            Caption("Por dispositivo", end = "Detecção automática")
            val devKeys = (listOf(st.deviceKey) + st.devices.keys).distinct()
            ListCard {
                devKeys.forEachIndexed { i, k ->
                    val live = k == st.deviceKey
                    val icon = when {
                        k.startsWith("dev:bt:") -> Ic.headphones
                        k == "dev:speaker" -> Ic.speaker
                        k.contains("car", ignoreCase = true) || (st.devices[k] ?: "").contains("car", true) -> Ic.car
                        else -> Ic.headphones
                    }
                    SlotRow(i > 0, icon, st.devices[k] ?: st.deviceName,
                        if (live) ("Conectado agora" + (if (st.slots.containsKey(k)) " · aplicado" else "")) else kindOf(k),
                        st.slots[k]?.label ?: "Geral", live) { assignKey = k }
                }
            }

            Spacer(Modifier.height(4.dp))
            Caption("Por fonte de áudio", end = "Detecção automática")
            val nowSrc = Store.sourceOf(st.nowPkg)
            ListCard {
                Store.SOURCES.entries.forEachIndexed { i, (k, name) ->
                    val live = st.nowPkg != null && k == nowSrc
                    val icon = when (k) { "src:spotify" -> Ic.music; "src:youtube" -> Ic.play; "src:social" -> Ic.social; else -> Ic.apps }
                    val sub = when (k) {
                        "src:spotify" -> "Spotify e Spotify Lite"
                        "src:youtube" -> "YouTube e YouTube Music"
                        "src:social" -> "Facebook, Instagram, WhatsApp"
                        else -> "Qualquer outro app"
                    }
                    SlotRow(i > 0, icon, name, if (live) "Tocando agora · ${st.nowPkg}" else sub, st.slots[k]?.label ?: "Geral", live) { assignKey = k }
                }
            }
            Spacer(Modifier.height(D.gap))
        }
    }

    if (newProfile) NameDialog("Novo perfil (salve geral)", onDismiss = { newProfile = false }) { n -> Store.saveProfile(n); newProfile = false }

    profileMenu?.let { n ->
        ChoiceDialog("Perfil \"$n\"", listOf("Carregar em ${Store.labelOf(st.target, st)}", "Renomear", "Excluir"),
            onDismiss = { profileMenu = null }) { i ->
            when (i) { 0 -> Store.loadProfile(n); 1 -> rename = n; 2 -> Store.deleteProfile(n) }
            profileMenu = null
        }
    }
    rename?.let { n ->
        NameDialog("Renomear perfil", initial = n, confirm = "Renomear", onDismiss = { rename = null }) { new ->
            Store.renameProfile(n, new); rename = null
        }
    }
    assignKey?.let { k ->
        val names = st.profiles.keys.toList()
        val opts = listOf("Editar o som de ${Store.labelOf(k, st)} agora") + names.map { "Usar perfil \"$it\"" } + "Usar a configuração Geral"
        ChoiceDialog(Store.labelOf(k, st), opts, onDismiss = { assignKey = null }) { i ->
            when {
                i == 0 -> { Store.setTarget(k); goEq() }
                i <= names.size -> Store.assign(k, names[i - 1])
                else -> Store.assign(k, null)
            }
            assignKey = null
        }
    }
}

private fun kindOf(k: String) = when {
    k.startsWith("dev:bt:") -> "Bluetooth"
    k.startsWith("dev:usb:") -> "USB"
    k == "dev:wired" -> "Saída P2 / USB-C"
    k == "dev:speaker" -> "Saída interna"
    else -> "Saída de áudio"
}

@Composable
private fun ListCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(D.panelRadius)).background(C.card)
        .border(1.dp, C.line, RoundedCornerShape(D.panelRadius))) { content() }
}

@Composable
private fun SlotRow(divider: Boolean, icon: ImageVector, name: String, sub: String, profile: String, live: Boolean, onClick: () -> Unit) {
    val accent = LocalTheme.current.accentC
    if (divider) HorizontalDivider(color = C.line2, thickness = 1.dp)
    Row(
        Modifier.fillMaxWidth().height(52.dp).combinedClickable(onClick = onClick).padding(horizontal = D.gap),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(D.gap),
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(C.card2), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (live) accent else C.muted, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(name, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = if (live) accent else C.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(C.card2)
                .border(1.dp, C.chipLine, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(profile, color = C.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        Icon(Ic.chevron, null, tint = C.dotOff, modifier = Modifier.size(14.dp))
    }
}

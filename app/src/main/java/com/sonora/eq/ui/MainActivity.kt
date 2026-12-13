@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.sonora.eq.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.eq.engine.Engine
import com.sonora.eq.model.Store
import com.sonora.eq.service.AudioService

class MainActivity : ComponentActivity() {

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (Store.now.master) AudioService.start(this)
        setContent { SonoraApp() }
    }

    override fun onResume() {
        super.onResume()
        Engine.refreshPermissions()
        Engine.refreshDevice()
        Engine.scanSoon()
    }
}

@Composable
fun SonoraApp() {
    val st by Store.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    CompositionLocalProvider(LocalTheme provides st.theme) {
        Column(Modifier.fillMaxSize().background(st.theme.bgC)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> EqScreen(st, goSetup = { tab = 4 })
                    1 -> DynamicsScreen(st)
                    2 -> EffectsScreen(st)
                    3 -> ProfilesScreen(st, goEq = { tab = 0 })
                    else -> ColorsScreen(st)
                }
            }
            HorizontalDivider(color = C.line2, thickness = 1.dp)
            Row(Modifier.fillMaxWidth().height(64.dp)) {
                val items = listOf<Pair<String, ImageVector>>("EQ" to Ic.eq, "Dinâmica" to Ic.dyn, "Efeitos" to Ic.fx,
                    "Perfis" to Ic.list, "Cores" to Ic.palette)
                items.forEachIndexed { i, (label, icon) ->
                    val sel = i == tab
                    val color = if (sel) st.theme.accentC else C.muted
                    Column(
                        Modifier.weight(1f).fillMaxWidth().height(64.dp)
                            .combinedClickable(onClick = { tab = i })
                            .semantics { role = Role.Tab; selected = sel },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                        Text(label, color = color, fontSize = 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}

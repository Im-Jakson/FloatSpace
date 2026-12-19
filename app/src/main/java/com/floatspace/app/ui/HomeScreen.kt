package com.floatspace.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floatspace.app.data.Diagnostics
import com.floatspace.app.data.LaunchableApp
import com.floatspace.app.data.Prefs
import com.floatspace.app.overlay.FloatService

@Composable
fun HomeScreen(
    prefs: Prefs,
    apps: List<LaunchableApp>,
    diag: Diagnostics,
    onGoSetup: () -> Unit,
    onAddApps: () -> Unit,
    onLaunch: (LaunchableApp) -> Unit,
) {
    val byPkg = remember(apps) { apps.associateBy { it.packageName } }
    val sideApps = prefs.sidebarApps.mapNotNull { byPkg[it] }
    val ready = diag.overlay && diag.shizukuGranted
    val badge = if (ready) "Siap" else "Atur"
    val detail = when {
        !diag.overlay -> "Izin tampil di atas aplikasi belum aktif"
        !diag.shizukuGranted -> "Shizuku belum aktif atau belum diberi izin"
        !diag.accessibility -> "Siap. Aktifkan Aksesibilitas agar sidebar tidak hilang"
        else -> "Izin, Shizuku, dan Aksesibilitas sudah aktif"
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 110.dp),
    ) {
        ScreenTitle("FloatSpace")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Jendela mengambang", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(detail, fontSize = 14.sp, color = Muted)
                }
                Badge(badge, ready)
            }
            if (!ready || !diag.accessibility) {
                Button(
                    onClick = onGoSetup,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF06182E)),
                ) { Text("Buka Setup", fontWeight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            Text("Aplikasi sidebar (" + prefs.sidebarApps.size + ")", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                if (prefs.sidebarOn) "Ketuk untuk membuka dalam jendela mengambang." else "Sidebar mati. Nyalakan di Setelan, lalu Sidebar.",
                fontSize = 13.sp, color = Muted, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
            )
            val cells: List<LaunchableApp?> = sideApps + listOf<LaunchableApp?>(null)
            cells.chunked(4).forEach { rowItems ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    rowItems.forEach { app ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            if (app != null) {
                                AppChip(app) { onLaunch(app) }
                            } else {
                                Column(
                                    Modifier.width(68.dp).clip(RoundedCornerShape(14.dp)).clickable { onAddApps() },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("+", fontSize = 24.sp, color = Color.White) }
                                    Text("Tambah", fontSize = 12.sp, color = Muted, maxLines = 1)
                                }
                            }
                        }
                    }
                    repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun AppRow(list: List<LaunchableApp>, empty: String, onLaunch: (LaunchableApp) -> Unit) {
    if (list.isEmpty()) {
        Text(empty, color = Muted, fontSize = 14.sp)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach { AppChip(it) { onLaunch(it) } }
        }
    }
}

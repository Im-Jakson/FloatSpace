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
    onLaunch: (LaunchableApp) -> Unit,
) {
    val byPkg = remember(apps) { apps.associateBy { it.packageName } }
    val recent = prefs.recents.mapNotNull { byPkg[it] }.take(4)
    val sideApps = prefs.sidebarApps.mapNotNull { byPkg[it] }.take(4)
    val context = androidx.compose.ui.platform.LocalContext.current
    val ready = diag.overlay && diag.freeform && diag.shizukuGranted
    val badge = when { !diag.overlay -> "Atur"; !diag.shizukuGranted -> "Atur"; !diag.freeform -> "Cek"; else -> "Siap" }
    val detail = when {
        !diag.overlay -> "Izin tampil di atas aplikasi belum aktif"
        !diag.shizukuGranted -> "Shizuku belum aktif atau belum diberi izin"
        !diag.freeform -> "Mode jendela bebas belum aktif di HP ini"
        else -> "Izin, Shizuku, dan mode jendela bebas sudah aktif"
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 110.dp),
    ) {
        ScreenTitle("FloatSpace")
        GlassCard {
            Text(
                "Buka aplikasi favoritmu dalam jendela mengambang. Balas chat sambil lihat peta, atau nonton video sambil cek pesan, tanpa pindah-pindah layar.",
                color = Muted, fontSize = 15.sp, lineHeight = 22.sp,
            )
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Jendela mengambang", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(detail, fontSize = 14.sp, color = Muted)
                }
                Badge(badge, ready)
            }
            if (!ready) {
                Button(
                    onClick = onGoSetup,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF06182E)),
                ) { Text("Buka Setup", fontWeight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sidebar", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("Garis di tepi layar untuk membuka aplikasi pilihan", fontSize = 13.sp, color = Muted)
                }
                FsSwitch(prefs.sidebarOn) { on ->
                    if (on && !diag.overlay) {
                        android.widget.Toast.makeText(context, "Aktifkan izin tampil di atas aplikasi lain dulu.", android.widget.Toast.LENGTH_LONG).show()
                        onGoSetup()
                    } else {
                        prefs.updateSidebarOn(on)
                        if (on) FloatService.start(context) else FloatService.stop(context)
                    }
                }
            }
            if (!diag.overlay) {
                Text("Butuh izin tampil di atas aplikasi lain. Atur di Setup.", fontSize = 13.sp, color = WarnText, modifier = Modifier.padding(top = 10.dp))
            }
            SectionLabel("Posisi")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OptionPill("Kiri", prefs.sidebarSide == "left", Modifier.weight(1f)) { prefs.updateSidebarSide("left") }
                OptionPill("Kanan", prefs.sidebarSide == "right", Modifier.weight(1f)) { prefs.updateSidebarSide("right") }
            }
            Text("Geser garis sidebar ke atas atau bawah untuk memindahkannya.", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("Ukuran", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(listOf("Kecil", "Sedang", "Besar")[prefs.sidebarSize], color = Muted, fontSize = 14.sp)
            }
            ChoiceSlider(prefs.sidebarSize, listOf("Kecil", "Sedang", "Besar")) { prefs.updateSidebarSize(it) }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Text("Transparansi menu samping", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(listOf("Pekat", "Sedang", "Bening")[prefs.sidebarAlpha.coerceIn(0, 2)], color = Muted, fontSize = 14.sp)
            }
            ChoiceSlider(prefs.sidebarAlpha.coerceIn(0, 2), listOf("Pekat", "Sedang", "Bening")) { prefs.updateSidebarAlpha(it) }
            SectionLabel("Aplikasi di sidebar (" + prefs.sidebarApps.size + ")")
            AppRow(sideApps, "Belum ada. Ketuk bintang pada aplikasi di tab Aplikasi.", onLaunch)
        }
    }
}

@Composable
private fun AppRow(list: List<LaunchableApp>, empty: String, onLaunch: (LaunchableApp) -> Unit) {
    if (list.isEmpty()) {
        Text(empty, color = Muted, fontSize = 14.sp)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach { AppChip(it) { onLaunch(it) } }
        }
    }
}

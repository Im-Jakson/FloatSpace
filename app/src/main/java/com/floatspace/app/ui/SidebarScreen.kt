package com.floatspace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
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
fun SidebarScreen(prefs: Prefs, apps: List<LaunchableApp>, diag: Diagnostics, onBack: () -> Unit, onGoSetup: () -> Unit, onLaunch: (LaunchableApp) -> Unit) {
    val byPkg = remember(apps) { apps.associateBy { it.packageName } }
    val sideApps = prefs.sidebarApps.mapNotNull { byPkg[it] }.take(4)
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 110.dp),
    ) {
        BackButton(onBack)
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Sidebar")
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
                Text("" + prefs.sidebarOpacity + "%", color = Muted, fontSize = 14.sp)
            }
            androidx.compose.material3.Slider(
                value = prefs.sidebarOpacity.toFloat(),
                onValueChange = { prefs.updateSidebarOpacity(it.toInt()) },
                valueRange = 15f..100f,
                colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent),
            )
            Text("Makin kecil makin bening.", fontSize = 12.sp, color = Muted)
            Row(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Text("Panjang garis", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text("" + prefs.handleLength + " dp", color = Muted, fontSize = 14.sp)
            }
            androidx.compose.material3.Slider(
                value = prefs.handleLength.toFloat(),
                onValueChange = { prefs.updateHandleLength(it.toInt()) },
                valueRange = 40f..240f,
                colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent),
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text("Lebar garis", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text("" + prefs.handleThickness + " dp", color = Muted, fontSize = 14.sp)
            }
            androidx.compose.material3.Slider(
                value = prefs.handleThickness.toFloat(),
                onValueChange = { prefs.updateHandleThickness(it.toInt()) },
                valueRange = 8f..36f,
                colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).height(110.dp),
                horizontalArrangement = if (prefs.sidebarSide == "left") Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shape = if (prefs.sidebarSide == "left") {
                    androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
                } else {
                    androidx.compose.foundation.shape.RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)
                }
                androidx.compose.foundation.layout.Box(
                    Modifier.width(prefs.handleThickness.dp).height((prefs.handleLength * 0.45f).dp)
                        .background(Color(0xFF222733), shape)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), shape),
                )
            }
            Text("Atur panjang dan lebar garis di tepi layar supaya enak disentuh.", fontSize = 12.sp, color = Muted)
            Text("Aplikasi sidebar dipilih dan ditampilkan di Menu Utama.", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

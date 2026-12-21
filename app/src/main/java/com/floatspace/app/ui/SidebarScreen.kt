package com.floatspace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
                    Text("Garis di tepi layar untuk membuka dock.", fontSize = 13.sp, color = Muted)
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
            Text("Geser garis ke atas atau bawah untuk memindahkannya.", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(14.dp))
        GlassCard {
            SectionLabel("Garis")
            SliderRow("Panjang", prefs.handleLength.toString() + " dp", prefs.handleLength.toFloat(), 40f..240f) { prefs.updateHandleLength(it) }
            SliderRow("Lebar", prefs.handleThickness.toString() + " dp", prefs.handleThickness.toFloat(), 8f..36f) { prefs.updateHandleThickness(it) }
            SliderRow("Transparansi", prefs.sidebarOpacity.toString() + "%", prefs.sidebarOpacity.toFloat(), 15f..100f) { prefs.updateSidebarOpacity(it) }
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).height(110.dp),
                horizontalArrangement = if (prefs.sidebarSide == "left") Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shape = if (prefs.sidebarSide == "left") RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
                else RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)
                Box(
                    Modifier.width(prefs.handleThickness.dp).height((prefs.handleLength * 0.45f).dp)
                        .background(Color(0xFF222733), shape)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), shape),
                )
            }
            Text("Makin kecil transparansi, makin bening.", fontSize = 12.sp, color = Muted)
        }

        Spacer(Modifier.height(14.dp))
        GlassCard {
            SectionLabel("Dock")
            SliderRow("Tombol", prefs.dockButton.toString() + " dp", prefs.dockButton.toFloat(), 32f..64f) { prefs.updateDockButton(it) }
            SliderRow("Lebar", prefs.dockPadding.toString() + " dp", prefs.dockPadding.toFloat(), 4f..28f) { prefs.updateDockPadding(it) }
            SliderRow("Panjang maksimal", prefs.dockLength.toString() + "%", prefs.dockLength.toFloat(), 30f..95f) { prefs.updateDockLength(it) }
            Text(
                "Kalau aplikasinya lebih banyak dari panjang dock, dock bisa digulir atas dan bawah. Aplikasi dipilih di tab Aplikasi dan tampil di Menu Utama.",
                fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun SliderRow(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
        Text(valueText, color = Muted, fontSize = 14.sp)
    }
    Slider(
        value = value,
        onValueChange = { onChange(it.toInt()) },
        valueRange = range,
        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent),
    )
}

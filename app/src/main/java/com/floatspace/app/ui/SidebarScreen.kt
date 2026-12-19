package com.floatspace.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floatspace.app.data.Diagnostics
import com.floatspace.app.data.LaunchableApp
import com.floatspace.app.data.Prefs
import com.floatspace.app.overlay.FloatService

@Composable
fun SidebarScreen(prefs: Prefs, apps: List<LaunchableApp>, diag: Diagnostics, onBack: () -> Unit, onGoSetup: () -> Unit) {
    val context = LocalContext.current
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
                    Text("Aktifkan sidebar", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("Garis tipis di tepi layar. Ketuk atau geser ke dalam untuk membuka daftar aplikasi.", fontSize = 13.sp, color = Muted)
                }
                SidebarSwitch(prefs.sidebarOn) { on ->
                    if (on && !diag.overlay) {
                        Toast.makeText(context, "Aktifkan izin tampil di atas aplikasi lain dulu.", Toast.LENGTH_LONG).show()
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
            if (!diag.shizukuGranted) {
                Text(
                    "Shizuku belum aktif. Tanpa Shizuku, aplikasi dibuka lewat cara lama dan biasanya tidak mengambang. Atur di Setup.",
                    fontSize = 13.sp, color = WarnText, modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            SectionLabel("Posisi")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SideOption("Kiri", prefs.sidebarSide == "left", Modifier.weight(1f)) { prefs.updateSidebarSide("left") }
                SideOption("Kanan", prefs.sidebarSide == "right", Modifier.weight(1f)) { prefs.updateSidebarSide("right") }
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            SectionLabel("Aplikasi di sidebar (" + prefs.sidebarApps.size + ")")
            if (apps.isEmpty()) {
                Text("Tidak ada aplikasi yang bisa ditampilkan.", color = Muted, fontSize = 14.sp)
            }
            apps.forEach { app ->
                Row(
                    Modifier.fillMaxWidth().clickable { prefs.toggleSidebarApp(app.packageName) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app.icon, 40.dp)
                    Text(app.label, color = Color.White, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    SidebarSwitch(app.packageName in prefs.sidebarApps) { prefs.toggleSidebarApp(app.packageName) }
                }
            }
        }
    }
}

@Composable
private fun SideOption(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.height(56.dp).clip(shape)
            .background(if (selected) AccentSoft else Color.White.copy(alpha = 0.06f))
            .border(if (selected) 2.dp else 1.dp, if (selected) Accent else Color.White.copy(alpha = 0.14f), shape)
            .clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, fontWeight = FontWeight.SemiBold, color = Color.White) }
}

@Composable
private fun SidebarSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color(0xFF06182E), checkedTrackColor = Accent,
            uncheckedThumbColor = Color.White, uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

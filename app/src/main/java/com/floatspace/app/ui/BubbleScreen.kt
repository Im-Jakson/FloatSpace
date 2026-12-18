package com.floatspace.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.floatspace.app.data.Prefs
import com.floatspace.app.overlay.BubbleService

@Composable
fun BubbleScreen(prefs: Prefs, diag: Diagnostics, onBack: () -> Unit, onGoSetup: () -> Unit) {
    val context = LocalContext.current
    val sizes = listOf("Kecil", "Sedang", "Besar")
    fun refresh() { if (prefs.bubblesOn) BubbleService.start(context) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 110.dp),
    ) {
        BackButton(onBack)
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Bubble")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tampilkan bubble", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("Pintasan 4 aplikasi terakhir di tepi layar", fontSize = 13.sp, color = Muted)
                }
                BubbleSwitch(prefs.bubblesOn) { on ->
                    if (on && !diag.overlay) {
                        Toast.makeText(context, "Aktifkan izin tampil di atas aplikasi lain dulu.", Toast.LENGTH_LONG).show()
                        onGoSetup()
                    } else {
                        prefs.updateBubblesOn(on)
                        if (on) BubbleService.start(context) else BubbleService.stop(context)
                    }
                }
            }
            if (!diag.overlay) {
                Text("Butuh izin tampil di atas aplikasi lain. Atur di Setup.", fontSize = 13.sp, color = WarnText, modifier = Modifier.padding(top = 10.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            SectionLabel("Bentuk")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShapeOption("Bulat", true, prefs.bubbleShape == "circle", Modifier.weight(1f)) { prefs.updateBubbleShape("circle"); refresh() }
                ShapeOption("Kotak", false, prefs.bubbleShape == "square", Modifier.weight(1f)) { prefs.updateBubbleShape("square"); refresh() }
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            Row(Modifier.fillMaxWidth()) {
                Text("Ukuran bubble", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(sizes[prefs.bubbleSize], color = Muted, fontSize = 14.sp)
            }
            ChoiceSlider(prefs.bubbleSize, sizes) { prefs.updateBubbleSize(it); refresh() }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Menempel ke tepi layar", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text("Bubble menepi otomatis setelah digeser", fontSize = 13.sp, color = Muted)
                }
                BubbleSwitch(prefs.snapToEdge) { prefs.updateSnapToEdge(it); refresh() }
            }
        }
        Text(
            "Ketuk bubble untuk membuka aplikasinya, seret untuk memindah. Matikan lewat tombol di sini atau lewat notifikasi FloatSpace.",
            fontSize = 13.sp, color = Muted, modifier = Modifier.padding(start = 6.dp, top = 14.dp),
        )
    }
}

@Composable
private fun BubbleSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color(0xFF06182E), checkedTrackColor = Accent,
            uncheckedThumbColor = Color.White, uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
private fun ShapeOption(label: String, circle: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.height(112.dp).clip(shape)
            .background(if (selected) AccentSoft else Color.White.copy(alpha = 0.06f))
            .border(if (selected) 2.dp else 1.dp, if (selected) Accent else Color.White.copy(alpha = 0.14f), shape)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShapePreview(circle, Color(0xFF1F8F4E))
            ShapePreview(circle, Color(0xFF2B7FC4))
            ShapePreview(circle, Color(0xFFD93228))
        }
        Spacer(Modifier.height(12.dp))
        Text(label, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

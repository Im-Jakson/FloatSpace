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
import androidx.compose.foundation.layout.size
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

@Composable
fun BubbleScreen(prefs: Prefs, diag: Diagnostics, onBack: () -> Unit, onGoSetup: () -> Unit) {
    val context = LocalContext.current
    val sizes = listOf("Kecil", "Sedang", "Besar")
    fun refresh() {}
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 110.dp),
    ) {
        BackButton(onBack)
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Bubble")
        GlassCard {
            Text(
                "Bubble muncul saat jendela mengambang diminimalkan lewat tombol – di bar jendela. Ketuk bubble untuk membuka lagi. Seret bubble ke tombol × di bawah layar untuk menutup aplikasinya.",
                fontSize = 14.sp, lineHeight = 20.sp, color = Muted,
            )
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
            val names = listOf("Putih", "Hitam", "Biru", "Merah", "Hijau")
            val dots = listOf(Color.White, Color.Black, Color(0xFF2F80ED), Color(0xFFE53935), Color(0xFF2EAD5B))
            Row(Modifier.fillMaxWidth()) {
                Text("Warna garis bubble", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(names[prefs.bubbleOutline.coerceIn(0, 4)], color = Muted, fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                dots.forEachIndexed { i, c ->
                    val sel = prefs.bubbleOutline == i
                    Box(
                        Modifier.size(46.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color(0xFF1C2430))
                            .border(if (sel) 4.dp else 3.dp, c, androidx.compose.foundation.shape.CircleShape)
                            .border(if (sel) 7.dp else 0.dp, if (sel) Accent.copy(alpha = 0.35f) else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                            .clickable { prefs.updateBubbleOutline(i) },
                    )
                }
            }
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

package com.floatspace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floatspace.app.data.Diagnostics
import com.floatspace.app.data.Prefs

const val VERSION_LABEL = "0.3.0-beta.1"

fun wallpaperName(key: String) = when (key) {
    "gray" -> "Abu gelap"
    "navy" -> "Biru malam"
    "green" -> "Hijau tua"
    "gallery" -> "Dari galeri"
    "phone" -> "Wallpaper HP"
    else -> "Hitam polos"
}

@Composable
fun SettingsScreen(prefs: Prefs, diag: Diagnostics, onNav: (Screen) -> Unit) {
    var about by remember { mutableStateOf(false) }
    val pending = listOf(diag.overlay, diag.notifications, diag.battery, diag.freeform).count { !it }
    val sizeNames = listOf("kecil", "sedang", "besar")
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 110.dp),
    ) {
        ScreenTitle("Setelan")
        GlassCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 2.dp)) {
            SettingRow(Color(0xFF2A74D8), Icons.Rounded.Image, "Wallpaper", wallpaperName(prefs.wallpaper)) { onNav(Screen.WALLPAPER) }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(
                Color(0xFFD98A1E), Icons.Rounded.Build, "Setup",
                if (pending == 0) "Semua langkah selesai" else "$pending langkah belum selesai",
                badge = if (pending == 0) null else "Atur",
            ) { onNav(Screen.SETUP) }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(
                Color(0xFF8A4FD1), Icons.Rounded.RadioButtonUnchecked, "Bubble",
                (if (prefs.bubblesOn) "Aktif, " else "Mati, ") +
                    (if (prefs.bubbleShape == "circle") "bulat" else "kotak") + ", ukuran " + sizeNames[prefs.bubbleSize],
            ) { onNav(Screen.BUBBLE) }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF1F9D8A), Icons.Rounded.Layers, "Ukuran jendela awal", sizeNames[prefs.windowSize].replaceFirstChar { it.uppercase() }) {
                prefs.updateWindowSize((prefs.windowSize + 1) % 3)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF3A8FD9), Icons.Rounded.Opacity, "Transparansi", listOf("Pekat", "Sedang", "Bening")[prefs.glass]) {
                prefs.updateGlass((prefs.glass + 1) % 3)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF5B6270), Icons.Rounded.Language, "Bahasa", "Indonesia", chevron = false) {}
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF5B6270), Icons.Rounded.Info, "Tentang FloatSpace", "Versi $VERSION_LABEL") { about = true }
        }
    }
    if (about) {
        AlertDialog(
            onDismissRequest = { about = false },
            title = { Text("FloatSpace $VERSION_LABEL") },
            text = {
                Text(
                    "Versi beta untuk menguji jendela mengambang di berbagai HP. Hasil bisa beda tiap merek dan versi Android.\n\nCreated by: Jakson & Claude",
                )
            },
            confirmButton = { TextButton(onClick = { about = false }) { Text("Tutup") } },
        )
    }
}

@Composable
private fun SettingRow(
    color: Color,
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    chevron: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(66.dp).clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 13.sp, color = Muted, maxLines = 1)
        }
        if (badge != null) Badge(badge, false)
        else if (chevron) Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
    }
}

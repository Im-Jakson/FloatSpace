package com.floatspace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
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

const val VERSION_LABEL = "0.9.4-beta.1"
private const val GITHUB_URL = "https://github.com/Im-Jakson/FloatSpace"
private const val SAWERIA_URL = "https://saweria.co/Anonimusy"

fun wallpaperName(key: String) = when (key) {
    "gray" -> "Abu gelap"
    "navy" -> "Biru malam"
    "green" -> "Hijau tua"
    "gallery" -> "Dari galeri"
    else -> "Hitam polos"
}

@Composable
fun SettingsScreen(prefs: Prefs, diag: Diagnostics, onNav: (Screen) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var about by remember { mutableStateOf(false) }
    var kbDialog by remember { mutableStateOf(false) }
    var modeDialog by remember { mutableStateOf(false) }
    val pending = listOf(diag.overlay, diag.notifications, diag.battery || prefs.batteryManual, diag.shizukuGranted, diag.accessibility).count { !it }
    val sizeNames = listOf("kecil", "sedang", "besar")
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 110.dp),
    ) {
        ScreenTitle("Setelan")
        GlassCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 2.dp)) {
            SettingRow(
                Color(0xFFD98A1E), Icons.Rounded.Build, "Setup",
                if (pending == 0) "Semua langkah selesai" else "$pending langkah belum selesai",
                badge = if (pending == 0) null else "Atur",
            ) { onNav(Screen.SETUP) }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(
                Color(0xFF8A4FD1), Icons.Rounded.RadioButtonUnchecked, "Bubble",
                (if (prefs.bubbleShape == "circle") "Bulat" else "Kotak") + ", ukuran " + sizeNames[prefs.bubbleSize],
            ) { onNav(Screen.BUBBLE) }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF3F7DD8), Icons.Rounded.Menu, "Sidebar", if (prefs.sidebarOn) "Aktif, " + prefs.sidebarApps.size + " aplikasi" else "Mati") { onNav(Screen.SIDEBAR) }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF1F9D8A), Icons.Rounded.Layers, "Keyboard", if (prefs.keyboardInside) "Di dalam jendela" else "Di luar jendela") { kbDialog = true }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF6A5ACD), Icons.Rounded.Build, "Mode layar", if (prefs.displayPublic) "Ala Mi-Freeform (uji)" else "Standar") { modeDialog = true }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF2A74D8), Icons.Rounded.Image, "Wallpaper", wallpaperName(prefs.wallpaper)) { onNav(Screen.WALLPAPER) }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            SettingRow(Color(0xFF5B6270), Icons.Rounded.Info, "Tentang FloatSpace", "Versi $VERSION_LABEL") { about = true }
        }
    }
    if (kbDialog) {
        FsDialog("Keyboard", onDismiss = { kbDialog = false }) {
            Text("Tempat keyboard muncul saat mengetik di jendela mengambang.", fontSize = 14.sp, color = Muted)
            Spacer(Modifier.height(14.dp))
            ChoiceCard("Di dalam jendela", "Keyboard tampil di dalam jendela.", prefs.keyboardInside) {
                prefs.updateKeyboardInside(true); kbDialog = false
            }
            Spacer(Modifier.height(10.dp))
            ChoiceCard("Di luar jendela", "Keyboard tampil di bawah layar, seperti biasa.", !prefs.keyboardInside) {
                prefs.updateKeyboardInside(false); kbDialog = false
            }
        }
    }
    if (modeDialog) {
        FsDialog("Mode layar", onDismiss = { modeDialog = false }) {
            Text("Cara membuat layar tempat aplikasi berjalan. Berlaku untuk jendela yang dibuka setelah ini. Kalau file manager atau pemilih dokumen jadi kosong, coba mode uji.", fontSize = 14.sp, color = Muted)
            Spacer(Modifier.height(14.dp))
            ChoiceCard("Standar", "Layar dibuat server Shizuku.", !prefs.displayPublic) { prefs.updateDisplayPublic(false); modeDialog = false }
            Spacer(Modifier.height(10.dp))
            ChoiceCard("Ala Mi-Freeform (uji)", "Layar dibuat aplikasi dengan API publik.", prefs.displayPublic) { prefs.updateDisplayPublic(true); modeDialog = false }
        }
    }
    if (about) {
        FsDialog("FloatSpace", onDismiss = { about = false }) {
            Text("Versi $VERSION_LABEL", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Accent)
            Spacer(Modifier.height(8.dp))
            Text("Versi uji untuk jendela mengambang. Hasil bisa beda di tiap HP.", fontSize = 14.sp, color = Muted)
            Spacer(Modifier.height(14.dp))
            ChoiceCard("Traktir aku", "Dukung lewat Saweria.", false) { openLink(context, SAWERIA_URL) }
        }
    }
}

private fun openLink(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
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

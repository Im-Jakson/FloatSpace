package com.floatspace.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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

private fun open(context: Context, vararg intents: Intent) {
    for (i in intents) {
        if (runCatching { context.startActivity(i) }.isSuccess) return
    }
}

private fun pkgUri(context: Context) = Uri.parse("package:${context.packageName}")

@Composable
fun SetupScreen(diag: Diagnostics, onBack: () -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val notifSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) open(context, notifSettings)
        onRefresh()
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 110.dp),
    ) {
        BackButton(onBack)
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Setup")
        GlassCard {
            Text(
                "Lakukan langkah ini sekali saja. Nama menu bisa sedikit beda di tiap merek HP; kalau tidak ketemu, ketik kata kuncinya di kolom cari Pengaturan.",
                color = Muted, fontSize = 14.sp, lineHeight = 20.sp,
            )
        }
        StepCard(
            1, "Tampil di atas aplikasi lain", diag.overlay,
            listOf("Buka **Pengaturan** lalu **Aplikasi**.", "Pilih **FloatSpace**.", "Ketuk **Tampil di atas aplikasi lain**.", "Nyalakan tombol **Izinkan**."),
            button = "Buka pengaturan izin",
        ) { open(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri(context))) }
        StepCard(
            2, "Izinkan notifikasi", diag.notifications,
            listOf("Pengaturan, lalu Aplikasi, lalu **FloatSpace**.", "Ketuk **Notifikasi**.", "Nyalakan **Izinkan notifikasi**."),
            note = "Dipakai untuk tombol matikan bubble. Di Android 13 ke atas biasanya muncul popup izin.",
            button = "Izinkan notifikasi",
        ) {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else open(context, notifSettings)
        }
        StepCard(
            3, "Jangan dibatasi baterai", diag.battery,
            listOf("Pengaturan, lalu Aplikasi, lalu **FloatSpace**.", "Ketuk **Baterai**.", "Pilih **Tidak dibatasi**."),
            note = "Supaya bubble tidak ditutup sistem saat RAM penuh.",
            button = "Buka info aplikasi",
        ) { open(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(context))) }
        StepCard(
            4, "Mode jendela bebas", diag.freeform,
            listOf(
                "Buka **Pengaturan**, lalu **Tentang ponsel**, lalu **Versi**.",
                "Ketuk **Nomor build** 7 kali sampai muncul pesan mode pengembang aktif.",
                "Kembali ke Pengaturan dan buka **Opsi pengembang** (di sebagian HP ada di **Pengaturan tambahan**).",
                "Nyalakan **Aktifkan jendela mode bebas** dan **Paksa aktivitas agar dapat diubah ukurannya**.",
                "Restart HP.",
            ),
            note = "Tanpa ini sebagian besar HP tetap membuka aplikasi layar penuh. Tidak semua HP punya opsi ini.",
            button = "Buka opsi pengembang",
        ) {
            open(
                context,
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
                Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
                Intent(Settings.ACTION_SETTINGS),
            )
        }
        GlassCard(Modifier.padding(top = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberDot(5)
                Text("Cek perangkat", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(start = 10.dp))
            }
            Spacer(Modifier.height(8.dp))
            DiagRow("Izin tampil di atas aplikasi", if (diag.overlay) "Aktif" else "Belum", diag.overlay)
            DiagRow("Notifikasi", if (diag.notifications) "Aktif" else "Belum", diag.notifications)
            DiagRow("Baterai tidak dibatasi", if (diag.battery) "Ya" else "Belum", diag.battery)
            DiagRow("Jendela mode bebas", if (diag.freeform) "Tersedia" else "Belum terdeteksi", diag.freeform)
            DiagRow("Aktivitas di display sekunder", if (diag.secondaryDisplay) "Tersedia" else "Tidak ada", diag.secondaryDisplay)
            DiagRow("Jumlah display", diag.displayCount.toString(), true)
            DiagRow("Android", diag.androidVersion, true)
            DiagRow("Perangkat", diag.device, true)
            Button(
                onClick = onRefresh,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White),
            ) { Text("Periksa ulang", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun NumberDot(n: Int) {
    Box(Modifier.size(24.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
        Text(n.toString(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
private fun StepCard(
    number: Int,
    title: String,
    done: Boolean,
    steps: List<String>,
    note: String? = null,
    button: String,
    onButton: () -> Unit,
) {
    GlassCard(Modifier.padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberDot(number)
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.weight(1f).padding(start = 10.dp))
            Badge(if (done) "Aktif" else "Atur", done)
        }
        steps.forEachIndexed { i, s ->
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Text((i + 1).toString(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Text(rich(s), fontSize = 14.sp, lineHeight = 20.sp, color = Color.White.copy(alpha = 0.88f), modifier = Modifier.padding(start = 10.dp))
            }
        }
        if (note != null) Text(note, fontSize = 13.sp, lineHeight = 19.sp, color = Muted, modifier = Modifier.padding(top = 10.dp))
        Button(
            onClick = onButton,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (done) Color.White.copy(alpha = 0.16f) else Accent,
                contentColor = if (done) Color.White else Color(0xFF06182E),
            ),
        ) { Text(button, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun DiagRow(label: String, value: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, color = Muted, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (ok) OkText else WarnText)
    }
}

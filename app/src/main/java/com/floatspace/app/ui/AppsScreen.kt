package com.floatspace.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floatspace.app.data.LaunchableApp
import com.floatspace.app.data.Prefs

@Composable
fun AppsScreen(prefs: Prefs, apps: List<LaunchableApp>, onLaunch: (LaunchableApp) -> Unit) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    val matched = remember(apps, search) { apps.filter { it.label.contains(search, true) || it.packageName.contains(search, true) } }
    val list = when (filter) {
        1 -> matched.filter { it.packageName in prefs.sidebarApps }
        2 -> prefs.recents.mapNotNull { p -> matched.firstOrNull { it.packageName == p } }
        else -> matched
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenTitle("Aplikasi") }
        item {
            Text(
                "Ketuk bintang untuk menaruh aplikasi di sidebar. Ketuk aplikasi untuk membukanya.",
                fontSize = 13.sp, color = Muted, modifier = Modifier.padding(start = 6.dp),
            )
        }
        item {
            OutlinedTextField(
                value = search, onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Cari aplikasi", color = Muted) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Muted) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Accent, unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Accent,
                    focusedContainerColor = Color.White.copy(alpha = 0.08f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
                ),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Semua", "Sidebar", "Terakhir").forEachIndexed { i, t ->
                    val on = filter == i
                    Box(
                        Modifier.clip(RoundedCornerShape(18.dp))
                            .background(if (on) AccentSoft else Color.White.copy(alpha = 0.08f))
                            .clickable { filter = i }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                }
            }
        }
        if (list.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        when (filter) {
                            1 -> "Belum ada aplikasi di sidebar. Ketuk bintang pada aplikasi untuk menambahkannya."
                            2 -> "Belum ada aplikasi yang dibuka lewat FloatSpace."
                            else -> "Aplikasi tidak ditemukan."
                        },
                        color = Muted, fontSize = 14.sp,
                    )
                }
            }
        } else {
            items(list, key = { it.packageName }, contentType = { 0 }) { app ->
                val fav = app.packageName in prefs.sidebarApps
                Row(
                    Modifier.fillMaxWidth().glass(22.dp).clickable { onLaunch(app) }.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app.bitmap, 42.dp)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(app.label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
                    }
                    IconButton(onClick = { prefs.toggleSidebarApp(app.packageName) }) {
                        Icon(
                            if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Tambah ke sidebar",
                            tint = if (fav) Color(0xFFFFC46B) else Muted,
                        )
                    }
                }
            }
        }
    }
}

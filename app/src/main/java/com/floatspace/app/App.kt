package com.floatspace.app

import android.app.Activity
import android.content.Intent
import android.provider.MediaStore
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.floatspace.app.data.LaunchableApp
import com.floatspace.app.data.Prefs
import com.floatspace.app.data.loadApps
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.floatspace.app.data.readDiagnostics
import com.floatspace.app.launch.FloatLauncher
import com.floatspace.app.data.Shizu
import com.floatspace.app.overlay.FloatService
import com.floatspace.app.ui.saveWallpaperCopy
import com.floatspace.app.ui.Accent
import com.floatspace.app.ui.AppBackground
import com.floatspace.app.ui.AppsScreen
import com.floatspace.app.ui.BubbleScreen
import com.floatspace.app.ui.GlassLevels
import com.floatspace.app.ui.HomeScreen
import com.floatspace.app.ui.Ink
import com.floatspace.app.ui.LocalGlass
import com.floatspace.app.ui.Screen
import com.floatspace.app.ui.SettingsScreen
import com.floatspace.app.ui.SetupScreen
import com.floatspace.app.ui.TabBar
import com.floatspace.app.ui.WallpaperScreen

@Composable
fun FloatSpaceApp(resumeTick: Int) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val prefs = remember { Prefs(context) }
    val apps by produceState(initialValue = emptyList<com.floatspace.app.data.LaunchableApp>()) {
        value = withContext(Dispatchers.Default) { loadApps(context) }
    }
    var screen by remember { mutableStateOf(if (activity.intent?.getStringExtra("open") == "sidebar") Screen.APPS else Screen.HOME) }
    var manualRefresh by remember { mutableIntStateOf(0) }
    val diag = remember(resumeTick, manualRefresh) { readDiagnostics(context) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            val saved = saveWallpaperCopy(context, uri)
            if (saved != null) prefs.setWallpaper("gallery", saved)
            else Toast.makeText(context, "Gambar tidak bisa dibaca. Coba gambar lain.", Toast.LENGTH_LONG).show()
        }
    }

    fun launchApp(app: LaunchableApp) {
        prefs.pushRecent(app.packageName)
        if (Shizu.granted() && Settings.canDrawOverlays(context)) {
            FloatService.open(context, app.packageName)
        } else {
            FloatLauncher.launch(context, app.packageName, prefs.windowSize)
                .onFailure {
                    Toast.makeText(context, "Tidak bisa membuka aplikasi: " + (it.localizedMessage ?: "kesalahan tidak diketahui"), Toast.LENGTH_LONG).show()
                }
            Toast.makeText(
                context,
                "Shizuku atau izin overlay belum siap, jadi aplikasi dibuka lewat cara lama dan biasanya layar penuh. Atur di Setelan > Setup.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    BackHandler(enabled = screen.sub) { screen = Screen.SETTINGS }

    CompositionLocalProvider(
        LocalGlass provides GlassLevels[prefs.glass],
        LocalContentColor provides Color.White,
    ) {
        MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Ink, surface = Ink)) {
            Box(Modifier.fillMaxSize()) {
                AppBackground(prefs)
                when (screen) {
                    Screen.HOME -> HomeScreen(prefs, apps, diag, onGoSetup = { screen = Screen.SETUP }, onAddApps = { screen = Screen.APPS }, onLaunch = { launchApp(it) })
                    Screen.APPS -> AppsScreen(prefs, apps, onLaunch = { launchApp(it) })
                    Screen.SETTINGS -> SettingsScreen(prefs, diag, onNav = { screen = it })
                    Screen.WALLPAPER -> WallpaperScreen(prefs, onBack = { screen = Screen.SETTINGS }, onPickGallery = {
                        runCatching { picker.launch(Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)) }
                            .onFailure { Toast.makeText(context, "Tidak ada aplikasi galeri di HP ini.", Toast.LENGTH_LONG).show() }
                    })
                    Screen.SIDEBAR -> com.floatspace.app.ui.SidebarScreen(prefs, apps, diag, onBack = { screen = Screen.SETTINGS }, onGoSetup = { screen = Screen.SETUP }, onLaunch = { launchApp(it) })
                    Screen.BUBBLE -> BubbleScreen(prefs, diag, onBack = { screen = Screen.SETTINGS }, onGoSetup = { screen = Screen.SETUP })
                    Screen.SETUP -> SetupScreen(prefs, diag, onBack = { screen = Screen.SETTINGS }, onRefresh = { manualRefresh++ })
                }
                TabBar(
                    selected = screen.tab,
                    onSelect = { screen = listOf(Screen.HOME, Screen.APPS, Screen.SETTINGS)[it] },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
                )
            }
        }
    }
}

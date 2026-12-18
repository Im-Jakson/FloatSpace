package com.floatspace.app

import android.content.Intent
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
import com.floatspace.app.data.readDiagnostics
import com.floatspace.app.launch.FloatLauncher
import com.floatspace.app.overlay.BubbleService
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
    val apps = remember { loadApps(context) }
    var screen by remember { mutableStateOf(Screen.HOME) }
    var manualRefresh by remember { mutableIntStateOf(0) }
    val diag = remember(resumeTick, manualRefresh) { readDiagnostics(context) }

    val wall = prefs.wallpaper
    SideEffect {
        if (wall == "phone") activity.window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            prefs.setWallpaper("gallery", uri.toString())
        }
    }

    fun launchApp(app: LaunchableApp) {
        prefs.pushRecent(app.packageName)
        FloatLauncher.launch(context, app.packageName, prefs.windowSize)
            .onSuccess {
                Toast.makeText(
                    context,
                    "Permintaan jendela dikirim. Kalau tetap layar penuh, aktifkan mode jendela bebas di Setelan > Setup.",
                    Toast.LENGTH_LONG,
                ).show()
            }
            .onFailure {
                Toast.makeText(context, "Tidak bisa membuka aplikasi: " + (it.localizedMessage ?: "kesalahan tidak diketahui"), Toast.LENGTH_LONG).show()
            }
        if (prefs.bubblesOn) BubbleService.start(context)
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
                    Screen.HOME -> HomeScreen(prefs, apps, diag, onGoSetup = { screen = Screen.SETUP }, onLaunch = { launchApp(it) })
                    Screen.APPS -> AppsScreen(prefs, apps, onLaunch = { launchApp(it) })
                    Screen.SETTINGS -> SettingsScreen(prefs, diag, onNav = { screen = it })
                    Screen.WALLPAPER -> WallpaperScreen(prefs, onBack = { screen = Screen.SETTINGS }, onPickGallery = { picker.launch(arrayOf("image/*")) })
                    Screen.BUBBLE -> BubbleScreen(prefs, diag, onBack = { screen = Screen.SETTINGS }, onGoSetup = { screen = Screen.SETUP })
                    Screen.SETUP -> SetupScreen(diag, onBack = { screen = Screen.SETTINGS }, onRefresh = { manualRefresh++ })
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

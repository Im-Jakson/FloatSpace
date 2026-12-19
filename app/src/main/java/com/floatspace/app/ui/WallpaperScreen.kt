package com.floatspace.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.floatspace.app.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun wallpaperColor(key: String): Color = when (key) {
    "gray" -> Color(0xFF23262D)
    "navy" -> Color(0xFF0F1D33)
    "green" -> Color(0xFF0F2A24)
    else -> Color(0xFF0E1014)
}

@Composable
fun rememberGalleryBitmap(uriString: String?): ImageBitmap? {
    val context = LocalContext.current
    val state = produceState<ImageBitmap?>(null, uriString) {
        value = if (uriString == null) null else withContext(Dispatchers.IO) { decodeSampled(context, Uri.parse(uriString)) }
    }
    return state.value
}

private fun decodeSampled(context: Context, uri: Uri): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
}.getOrNull()

/** Latar belakang seluruh aplikasi sesuai pilihan di Setelan. */
@Composable
fun AppBackground(prefs: Prefs) {
    val bmp = if (prefs.wallpaper == "gallery") rememberGalleryBitmap(prefs.wallpaperUri) else null
    when {
        bmp != null -> Box(Modifier.fillMaxSize()) {
            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color(0x66000000)))
        }
        else -> Box(Modifier.fillMaxSize().background(wallpaperColor(prefs.wallpaper)))
    }
}

private data class Swatch(val key: String, val label: String, val color: Color?)

@Composable
fun WallpaperScreen(prefs: Prefs, onBack: () -> Unit, onPickGallery: () -> Unit) {
    val first = listOf(
        Swatch("black", "Hitam polos", Color(0xFF0E1014)),
        Swatch("gray", "Abu gelap", Color(0xFF23262D)),
        Swatch("navy", "Biru malam", Color(0xFF0F1D33)),
    )
    val second = listOf(
        Swatch("green", "Hijau tua", Color(0xFF0F2A24)),
        Swatch("gallery", "Dari galeri", null),
        Swatch("", "", null),
    )
    val bmp = if (prefs.wallpaper == "gallery") rememberGalleryBitmap(prefs.wallpaperUri) else null
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 110.dp),
    ) {
        BackButton(onBack)
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Wallpaper")
        GlassCard {
            SectionLabel("Pratinjau")
            val shape = RoundedCornerShape(22.dp)
            Box(
                Modifier.fillMaxWidth().height(150.dp).clip(shape)
                    .background(wallpaperColor(prefs.wallpaper))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
            ) {
                if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.offset(24.dp, 22.dp).size(190.dp, 104.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.16f)))
                Box(Modifier.offset(270.dp, 24.dp).size(40.dp).clip(CircleShape).background(Color(0xFF1F8F4E)).border(2.dp, Color.White, CircleShape))
                Box(Modifier.offset(270.dp, 76.dp).size(40.dp).clip(CircleShape).background(Color(0xFF2B7FC4)).border(2.dp, Color.White, CircleShape))
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            SectionLabel("Pilih latar belakang")
            SwatchRow(first, prefs, onPickGallery)
            Spacer(Modifier.height(14.dp))
            SwatchRow(second, prefs, onPickGallery)
        }
        Spacer(Modifier.height(14.dp))
        GlassCard {
            Row(Modifier.fillMaxWidth()) {
                Text("Transparansi kartu", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
                Text(listOf("Pekat", "Sedang", "Bening")[prefs.glass], color = Muted, fontSize = 14.sp)
            }
            ChoiceSlider(prefs.glass, listOf("Pekat", "Sedang", "Bening")) { prefs.updateGlass(it) }
        }
    }
}

@Composable
private fun SwatchRow(items: List<Swatch>, prefs: Prefs, onPickGallery: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { s ->
            if (s.key.isEmpty()) {
                Spacer(Modifier.weight(1f))
                return@forEach
            }
            val selected = prefs.wallpaper == s.key
            Column(Modifier.weight(1f)) {
                val shape = RoundedCornerShape(20.dp)
                Box(
                    Modifier.fillMaxWidth().height(96.dp).clip(shape)
                        .background(s.color ?: Color.White.copy(alpha = 0.06f))
                        .border(if (selected) 2.dp else 1.dp, if (selected) Accent else Color.White.copy(alpha = 0.14f), shape)
                        .clickable {
                            when (s.key) {
                                "gallery" -> onPickGallery()
                                else -> prefs.setWallpaper(s.key)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        selected -> Box(Modifier.size(28.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, null, tint = Color(0xFF06182E), modifier = Modifier.size(18.dp))
                        }
                        s.key == "gallery" -> Icon(Icons.Rounded.Add, null, tint = Color.White)
                    }
                }
                Text(s.label, fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
    }
}

/** Salin gambar pilihan dari galeri ke penyimpanan aplikasi supaya tetap terbaca. Mengembalikan alamat file. */
fun saveWallpaperCopy(context: Context, uri: Uri): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    var bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        ?: return@runCatching null
    val orientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees != 0f) {
        val m = Matrix().apply { postRotate(degrees) }
        bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }
    context.filesDir.listFiles { f -> f.name.startsWith("wallpaper_") }?.forEach { it.delete() }
    val file = java.io.File(context.filesDir, "wallpaper_" + System.currentTimeMillis() + ".jpg")
    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    Uri.fromFile(file).toString()
}.getOrNull()

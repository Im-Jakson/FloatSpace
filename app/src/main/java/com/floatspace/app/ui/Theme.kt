package com.floatspace.app.ui

import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.floatspace.app.data.LaunchableApp
import kotlin.math.roundToInt

val Ink = Color(0xFF0E1014)
val Accent = Color(0xFF8EC1FF)
val AccentSoft = Color(0x4D8EC1FF)
val Muted = Color(0xB8FFFFFF)
val OkText = Color(0xFF8CF5AD)
val OkBg = Color(0x3834C759)
val WarnText = Color(0xFFFFD08A)
val WarnBg = Color(0x38FFAA28)

/** Tingkat transparansi kartu: Pekat, Sedang, Bening. */
val GlassLevels = listOf(0.16f, 0.08f, 0.04f)
val LocalGlass = compositionLocalOf { 0.08f }

@Composable
fun Modifier.glass(radius: Dp = 26.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(Color.White.copy(alpha = LocalGlass.current))
        .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().glass().padding(padding), content = content)
}

@Composable
fun ScreenTitle(text: String) {
    Text(text, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 18.dp))
}

@Composable
fun SectionLabel(text: String) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Muted,
        modifier = Modifier.padding(start = 2.dp, bottom = 12.dp))
}

@Composable
fun Badge(text: String, ok: Boolean) {
    Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (ok) OkBg else WarnBg).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (ok) OkText else WarnText)
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    Box(
        Modifier.size(44.dp).glass(22.dp).clickable { onBack() },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Color.White) }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val items = listOf(
        "Menu Utama" to Icons.Rounded.Home,
        "Aplikasi" to Icons.Rounded.GridView,
        "Setelan" to Icons.Rounded.Settings,
    )
    val shape = RoundedCornerShape(32.dp)
    Row(
        modifier.fillMaxWidth().height(64.dp).clip(shape)
            .background(Color(0xE0282A30)).border(1.dp, Color.White.copy(alpha = 0.12f), shape).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEachIndexed { i, (label, icon) ->
            val on = i == selected
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(26.dp))
                    .background(if (on) AccentSoft else Color.Transparent).clickable { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, null, tint = if (on) Color.White else Muted, modifier = Modifier.size(22.dp))
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Muted)
            }
        }
    }
}

@Composable
fun AppIcon(icon: Drawable, size: Dp, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(icon.constantState?.newDrawable() ?: icon)
            }
        },
        modifier = modifier.size(size),
    )
}

@Composable
fun AppChip(app: LaunchableApp, onClick: () -> Unit) {
    Column(
        Modifier.width(68.dp).clip(RoundedCornerShape(14.dp)).clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AppIcon(app.icon, 46.dp)
        Text(app.label, fontSize = 12.sp, color = Muted, maxLines = 1, textAlign = TextAlign.Center)
    }
}

/** Teks dengan penanda **tebal**. */
fun rich(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
    }
}

@Composable
fun ChoiceSlider(index: Int, labels: List<String>, onChange: (Int) -> Unit) {
    Slider(
        value = index.toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        valueRange = 0f..(labels.size - 1).toFloat(),
        steps = labels.size - 2,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Accent,
            inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
        ),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Text(it, fontSize = 12.sp, color = Muted) }
    }
}

@Composable
fun ShapePreview(circle: Boolean, color: Color, size: Dp = 34.dp) {
    val shape = if (circle) CircleShape else RoundedCornerShape(size / 3)
    Box(Modifier.size(size).clip(shape).background(color).border(2.dp, Color.White, shape))
}

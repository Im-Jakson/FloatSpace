package com.floatspace.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun FsSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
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
fun OptionPill(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.height(52.dp).clip(shape)
            .background(if (selected) AccentSoft else Color.White.copy(alpha = 0.06f))
            .border(if (selected) 2.dp else 1.dp, if (selected) Accent else Color.White.copy(alpha = 0.14f), shape)
            .clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, fontWeight = FontWeight.SemiBold, color = Color.White) }
}

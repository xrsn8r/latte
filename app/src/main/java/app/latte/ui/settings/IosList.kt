package app.latte.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.latte.ui.Glyphs
import app.latte.ui.IosColors
import app.latte.ui.components.Glyph

/** Colours of an iOS "inset grouped" table. */
data class ListColors(
    val background: Color,
    val cell: Color,
    val label: Color,
    val secondary: Color,
    val separator: Color,
    val tint: Color,
    val destructive: Color,
) {
    companion object {
        fun of(dark: Boolean) = if (dark) {
            ListColors(Color.Black, Color(0xFF1C1C1E), Color.White, Color(0x99EBEBF5), Color(0xFF38383A), IosColors.BlueDark, IosColors.RedDark)
        } else {
            ListColors(Color(0xFFF2F2F7), Color.White, Color.Black, Color(0x993C3C43), Color(0xFFC6C6C8), IosColors.Blue, IosColors.Red)
        }
    }
}

@Composable
fun Section(colors: ListColors, header: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (header != null) {
            Text(
                header.uppercase(),
                color = colors.secondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 16.dp, bottom = 7.dp),
            )
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.cell), content = content)
        if (footer != null) {
            Text(
                footer,
                color = colors.secondary,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
            )
        }
        Spacer(Modifier.height(35.dp))
    }
}

@Composable
fun Separator(colors: ListColors, inset: Int = 16) {
    Box(Modifier.fillMaxWidth().padding(start = inset.dp).height(0.5.dp).background(colors.separator))
}

/** Rounded-square coloured glyph, as used to the left of iOS settings rows. */
@Composable
fun SettingsIcon(glyph: ImageVector, color: Color) {
    Box(Modifier.size(29.dp).background(color, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
        Glyph(glyph, Color.White, 19.dp)
    }
}

@Composable
fun ListRow(
    colors: ListColors,
    title: String,
    value: String? = null,
    icon: (@Composable () -> Unit)? = null,
    titleColor: Color = colors.label,
    chevron: Boolean = false,
    checked: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(14.dp))
        }
        Text(title, color = titleColor, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (value != null) Text(value, color = colors.secondary, fontSize = 17.sp)
        if (trailing != null) trailing()
        if (checked) Glyph(Glyphs.Check, colors.tint, 22.dp)
        if (chevron) {
            Spacer(Modifier.width(6.dp))
            Glyph(Glyphs.Chevron, colors.secondary.copy(alpha = 0.45f), 22.dp)
        }
    }
}

/** UISwitch. */
@Composable
fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val track by animateColorAsState(if (checked) IosColors.Green else Color(0x29787880), label = "track")
    val knob by animateDpAsState(if (checked) 22.dp else 2.dp, label = "knob")
    Box(
        Modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(track)
            .clickable { onChange(!checked) },
    ) {
        Box(
            Modifier
                .offset(x = knob, y = 2.dp)
                .size(27.dp)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

@Composable
fun ToggleRow(colors: ListColors, title: String, checked: Boolean, icon: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) {
    ListRow(colors, title, icon = icon, trailing = { IosSwitch(checked, onChange) })
}

@Composable
fun LargeTitle(text: String, colors: ListColors) {
    Text(
        text,
        color = colors.label,
        fontSize = 34.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 16.dp),
    )
}

@Composable
fun NavBar(colors: ListColors, title: String, back: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(44.dp)) {
        Row(
            Modifier.align(Alignment.CenterStart).clickable(onClick = onBack).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            Glyph(Glyphs.Chevron, colors.tint, 26.dp, Modifier.graphicsLayer { rotationZ = 180f })
            Text(back, color = colors.tint, fontSize = 17.sp)
        }
        Text(title, color = colors.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
    }
}

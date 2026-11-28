package app.latte.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.latte.data.AppEntry
import app.latte.data.Squircle
import app.latte.ui.LocalLook
import app.latte.ui.LocalVm
import app.latte.ui.Materials
import app.latte.ui.frosted
import kotlin.math.absoluteValue

/** iOS continuous-corner icon shape. */
object SquircleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Squircle.unitPoints
        val path = Path().apply {
            moveTo(p[0] * size.width, p[1] * size.height)
            var i = 2
            while (i < p.size) {
                lineTo(p[i] * size.width, p[i + 1] * size.height)
                i += 2
            }
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun rememberAppIcon(entry: AppEntry?): ImageBitmap? {
    val vm = LocalVm.current
    val generation by vm.appRepo.iconGeneration.collectAsState()
    val initial = entry?.let { vm.appRepo.cachedIcon(it.key) }
    return produceState(initialValue = initial, entry?.key, generation) {
        value = entry?.let { vm.appRepo.icon(it) }
    }.value
}

@Composable
fun AppIconImage(entry: AppEntry?, size: Dp, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val icon = rememberAppIcon(entry)
    Box(modifier.size(size)) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = entry?.label,
                modifier = Modifier.fillMaxSize(),
                filterQuality = FilterQuality.High,
                colorFilter = if (dimmed) ColorFilter.tint(Color(0x66000000), BlendMode.SrcAtop) else null,
            )
        } else {
            Box(Modifier.fillMaxSize().clip(SquircleShape).background(Color(0x33FFFFFF)))
        }
    }
}

/** A frosted folder tile showing a 3×3 preview of its first apps. */
@Composable
fun FolderIconView(
    apps: List<String>,
    size: Dp,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    wallpaperOnly: Boolean = true,
) {
    val vm = LocalVm.current
    val dark = LocalLook.current.dark
    val byKey by vm.appsByKey.collectAsState()
    val pad = size * 0.11f
    val gap = size * 0.055f
    val mini = (size - pad * 2 - gap * 2) / 3
    Box(
        modifier
            .size(size)
            .frosted(Materials.folderIcon(dark), SquircleShape, wallpaperOnly = wallpaperOnly)
            .graphicsLayer { alpha = if (dimmed) 0.75f else 1f },
    ) {
        Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (r in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until 3) {
                        val key = apps.getOrNull(r * 3 + c)
                        if (key != null) AppIconImage(byKey[key], mini) else Box(Modifier.size(mini))
                    }
                }
            }
        }
    }
}

private val labelShadow = Shadow(Color(0x73000000), Offset(0f, 1f), 4f)

@Composable
fun IconLabel(text: String, modifier: Modifier = Modifier, color: Color = Color.White) {
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            shadow = if (color == Color.White) labelShadow else null,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun BadgeBubble(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(CircleShape)
            .background(Color(0xFFFF3B30))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 13.sp,
        )
    }
}

/** The grey "−" shown on icons in jiggle mode. */
@Composable
fun RemoveBadge(modifier: Modifier = Modifier) {
    val dark = LocalLook.current.dark
    Box(
        modifier
            .size(23.dp)
            .frosted(Materials.pill(dark), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 10.dp, height = 2.dp).clip(RoundedCornerShape(1.dp)).background(if (dark) Color.White else Color.Black))
    }
}

@Composable
fun Glyph(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier.size(size))
}

/** Rotational wobble used in edit ("jiggle") mode. */
@Composable
fun Modifier.jiggle(active: Boolean, seed: Int): Modifier {
    if (!active) return this
    val transition = rememberInfiniteTransition(label = "jiggle")
    val s = seed.absoluteValue
    val duration = 230 + (s % 7) * 12
    val angle by transition.animateFloat(
        initialValue = -1.7f,
        targetValue = 1.7f,
        animationSpec = infiniteRepeatable(
            tween(duration, easing = LinearEasing),
            RepeatMode.Reverse,
            StartOffset(s % duration),
        ),
        label = "angle",
    )
    val bob by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(tween(duration + 70, easing = LinearEasing), RepeatMode.Reverse, StartOffset((s / 7) % duration)),
        label = "bob",
    )
    return this.graphicsLayer {
        rotationZ = angle
        translationY = bob * density
    }
}

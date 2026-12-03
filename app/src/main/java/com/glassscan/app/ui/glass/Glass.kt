package com.glassscan.app.ui.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassscan.app.ui.theme.LocalGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Estado de desenfoque de la pantalla actual: lo que esté marcado con hazeSource se verá a través del cristal. */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

/**
 * Material "Liquid Glass": fondo desenfocado y saturado, tinte translúcido, brillo superior
 * y un borde especular que capta la luz en la parte de arriba-izquierda.
 */
@Composable
fun Modifier.glass(
    shape: Shape,
    tint: Color? = null,
    elevation: Dp = 16.dp,
    blur: Dp = 28.dp,
): Modifier {
    val p = LocalGlass.current
    val haze = LocalHaze.current
    val style = HazeStyle(p.bgBottom, HazeTint(tint ?: p.glassTint), blur, 0.035f)
    val rim = Brush.linearGradient(
        0f to p.rimLight,
        0.35f to p.rimDark,
        0.7f to p.rimDark.copy(alpha = p.rimDark.alpha * 0.6f),
        1f to p.rimLight.copy(alpha = p.rimLight.alpha * 0.55f),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )
    return this
        .then(
            if (elevation > 0.dp && haze != null) Modifier.shadow(
                elevation, shape, clip = false,
                ambientColor = Color.Black.copy(alpha = if (p.dark) 0.5f else 0.18f),
                spotColor = Color.Black.copy(alpha = if (p.dark) 0.6f else 0.22f),
            ) else Modifier
        )
        .clip(shape)
        .then(if (haze != null) Modifier.hazeEffect(haze, style) else Modifier.background(tint?.copy(alpha = 0.9f) ?: p.glassFallback))
        .drawWithContent {
            // Brillo "líquido": luz superior y un reflejo inferior más suave.
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = p.gloss),
                    0.45f to Color.White.copy(alpha = p.gloss * 0.15f),
                    0.85f to Color.Transparent,
                    1f to Color.White.copy(alpha = p.gloss * 0.35f),
                )
            )
            drawContent()
        }
        .border(1.dp, rim, shape)
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    tint: Color? = null,
    elevation: Dp = 16.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(shape, tint, elevation), content = content)
}

/** Escala con muelle al pulsar, como los controles de iOS. */
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    pressedScale: Float = 0.92f,
    onLongClick: (() -> Unit)? = null,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    val base = this.scale(s)
    return if (onLongClick != null) {
        base.then(
            Modifier.combinedClickableCompat(source, enabled, onClick, onLongClick)
        )
    } else base.clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(
    source: MutableInteractionSource,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
): Modifier = this.then(
    Modifier.combinedClickable(
        interactionSource = source, indication = null, enabled = enabled,
        onClick = onClick, onLongClick = onLongClick,
    )
)

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconTint: Color = LocalGlass.current.text,
    tint: Color? = null,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .pressable(onClick, enabled)
            .size(size)
            .glass(CircleShape, tint, elevation = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = iconTint.copy(alpha = if (enabled) 1f else 0.35f), modifier = Modifier.size(size * 0.48f))
    }
}

/** Botón principal con degradado de acento y acabado de cristal. */
@Composable
fun AccentButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
) {
    val p = LocalGlass.current
    val shape = RoundedCornerShape(height / 2)
    Row(
        modifier
            .pressable(onClick, enabled, 0.95f)
            .height(height)
            .shadow(14.dp, shape, ambientColor = p.accent.copy(alpha = 0.5f), spotColor = p.accent.copy(alpha = 0.6f))
            .clip(shape)
            .background(Brush.linearGradient(listOf(p.accent, p.accent2)))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent, Color.White.copy(alpha = 0.08f))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.1f))), shape)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = Color.White.copy(alpha = if (enabled) 1f else 0.5f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Píldora de cristal (chip). */
@Composable
fun GlassPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    height: Dp = 38.dp,
) {
    val p = LocalGlass.current
    val shape = RoundedCornerShape(height / 2)
    val base = modifier.pressable(onClick).height(height)
    val styled = if (selected) {
        base.clip(shape)
            .background(Brush.linearGradient(listOf(p.accent, p.accent2)))
            .border(1.dp, Color.White.copy(alpha = 0.5f), shape)
    } else base.glass(shape, elevation = 0.dp)
    Row(
        styled.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = if (selected) Color.White else p.text
        if (icon != null) {
            Icon(icon, null, tint = c, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = c, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Fondo vivo con manchas de color difuminadas que se mueven lentamente. */
@Composable
fun LiquidBackground(modifier: Modifier = Modifier) {
    val p = LocalGlass.current
    val t = rememberInfiniteTransition(label = "bg")
    val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(0f, 1f, infiniteRepeatable(tween(11000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
        val w = size.width; val h = size.height
        val r = w * 0.75f
        val alpha = if (p.dark) 0.55f else 0.65f
        fun blob(c: Color, x: Float, y: Float, rad: Float) {
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = alpha), c.copy(alpha = 0f)), Offset(x, y), rad), rad, Offset(x, y))
        }
        blob(p.blobs[0], w * (0.1f + 0.3f * a), h * (0.12f + 0.1f * b), r)
        blob(p.blobs[1], w * (0.95f - 0.25f * b), h * (0.3f + 0.12f * a), r * 0.85f)
        blob(p.blobs[2], w * (0.2f + 0.2f * b), h * (0.72f - 0.1f * a), r * 0.9f)
        blob(p.blobs[3], w * (0.85f - 0.2f * a), h * (0.92f - 0.08f * b), r)
    }
}

/** Hoja inferior de cristal con fondo atenuado. */
@Composable
fun GlassSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss)
            )
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.82f, stiffness = 380f)) { it } + fadeIn(),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(220)),
        ) {
            Column(
                Modifier
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(10.dp)
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(34.dp), elevation = 24.dp)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp)
                        .clip(CircleShape).background(LocalGlass.current.textSecondary.copy(alpha = 0.4f))
                )
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}

/** Fila de acción para hojas de opciones. */
@Composable
fun SheetAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
    subtitle: String? = null,
) {
    val p = LocalGlass.current
    val c = if (destructive) p.danger else p.text
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(CircleShape)
                .background(if (destructive) p.danger.copy(alpha = 0.14f) else p.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (destructive) p.danger else p.accent, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(text, color = c, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, color = p.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Control segmentado de cristal (estilo iOS). */
@Composable
fun <T> GlassSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalGlass.current
    Row(
        modifier.fillMaxWidth().height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(p.text.copy(alpha = 0.07f))
            .padding(3.dp),
    ) {
        options.forEach { o ->
            val isSel = o == selected
            Box(
                Modifier.weight(1f).fillMaxSize()
                    .clip(RoundedCornerShape(17.dp))
                    .then(
                        if (isSel) Modifier
                            .background(if (p.dark) Color.White.copy(alpha = 0.18f) else Color.White)
                            .border(1.dp, Color.White.copy(alpha = if (p.dark) 0.25f else 0.9f), RoundedCornerShape(17.dp))
                        else Modifier
                    )
                    .clickable { onSelect(o) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(o), style = MaterialTheme.typography.labelMedium,
                    color = if (isSel) p.text else p.textSecondary, maxLines = 1,
                )
            }
        }
    }
}

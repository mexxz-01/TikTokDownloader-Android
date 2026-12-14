package com.mexxz.tiktokdownloader.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mexxz.tiktokdownloader.core.ThemeMode

// High-contrast Midnight Navy-Slate + Electric Crimson + Sky Cyan palette
val CrimsonAccent = Color(0xFFFF2E54)
val SkyCyan = Color(0xFF38BDF8)
val IndigoAccent = Color(0xFF818CF8)
val NavyBg = Color(0xFF101828)
val NavySurface = Color(0xFF1B263B)
val NavyCard = Color(0xFF24344D)
val SuccessGreen = Color(0xFF22C55E)
val WarningSky = Color(0xFF38BDF8)
val ErrorRed = Color(0xFFFF5A6E)

val LocalIsLiquidGlass = staticCompositionLocalOf { false }

private val DarkColors = darkColorScheme(
    primary = CrimsonAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5C1023),
    onPrimaryContainer = Color(0xFFFFD9E0),
    secondary = SkyCyan,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF123B58),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = IndigoAccent,
    onTertiary = Color.White,
    background = NavyBg,
    onBackground = Color.White,
    surface = NavySurface,
    onSurface = Color.White,
    surfaceVariant = NavyCard,
    onSurfaceVariant = Color(0xFFE2E8F0),
    outline = Color(0xFF425574)
)

private val LiquidGlassColors = darkColorScheme(
    primary = Color(0xFFFF3864),
    onPrimary = Color.White,
    primaryContainer = Color(0x55FF3864),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF5CE1E6),
    onSecondary = Color(0xFF042030),
    secondaryContainer = Color(0x3D5CE1E6),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFA5B4FC),
    onTertiary = Color.White,
    background = Color(0xFF091426),
    onBackground = Color.White,
    surface = Color(0x2EFFFFFF),
    onSurface = Color.White,
    surfaceVariant = Color(0x22FFFFFF),
    onSurfaceVariant = Color(0xFFF0F9FF),
    outline = Color(0x66FFFFFF)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFE11D48),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4E6),
    onPrimaryContainer = Color(0xFF4C0519),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = Color(0xFF4F46E5),
    onTertiary = Color.White,
    background = Color(0xFFF1F5F9),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF334155),
    outline = Color(0xFF94A3B8)
)

@Composable
fun TikTokDownloaderTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isLiquidGlass = themeMode == ThemeMode.LIQUID_GLASS
    val colorScheme = when (themeMode) {
        ThemeMode.LIQUID_GLASS -> LiquidGlassColors
        ThemeMode.DARK -> DarkColors
        ThemeMode.LIGHT -> LightColors
        ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) DarkColors else LightColors
    }

    CompositionLocalProvider(LocalIsLiquidGlass provides isLiquidGlass) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}

@Composable
fun LiquidGlassBackdrop() {
    val blurModifier = Modifier.graphicsLayer {
        renderEffect = RenderEffect
            .createBlurEffect(90f, 90f, Shader.TileMode.CLAMP)
            .asComposeRenderEffect()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF071326),
                        Color(0xFF0F2544),
                        Color(0xFF1A1E46),
                        Color(0xFF0A192F)
                    )
                )
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xAA00E5FF), Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.12f),
                    radius = size.width * 0.58f
                ),
                radius = size.width * 0.58f,
                center = Offset(size.width * 0.14f, size.height * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xAAFF2E63), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.26f),
                    radius = size.width * 0.60f
                ),
                radius = size.width * 0.60f,
                center = Offset(size.width * 0.88f, size.height * 0.26f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x997C3AED), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.62f),
                    radius = size.width * 0.64f
                ),
                radius = size.width * 0.64f,
                center = Offset(size.width * 0.22f, size.height * 0.62f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x8838BDF8), Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.88f),
                    radius = size.width * 0.58f
                ),
                radius = size.width * 0.58f,
                center = Offset(size.width * 0.82f, size.height * 0.88f)
            )
        }
    }
}

@Composable
fun Modifier.liquidGlassPanel(
    shape: Shape = RoundedCornerShape(22.dp),
    tintAlpha: Float = 0.13f,
    rimWidth: Dp = 1.15.dp
): Modifier {
    val isGlass = LocalIsLiquidGlass.current
    if (!isGlass) return this
    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = tintAlpha + 0.08f),
                    Color.White.copy(alpha = tintAlpha),
                    Color(0xFF93C5FD).copy(alpha = tintAlpha * 0.65f)
                )
            ),
            shape = shape
        )
        .border(
            width = rimWidth,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.68f),
                    Color(0xFFBAE6FD).copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.45f)
                )
            ),
            shape = shape
        )
}

@Composable
fun glassCardColor(fallback: Color, alpha: Float = 0.13f): Color {
    return if (LocalIsLiquidGlass.current) {
        Color(0xFF10223E).copy(alpha = 0.42f + alpha * 0.3f)
    } else fallback
}

@Composable
fun glassCardBorder(fallback: BorderStroke): BorderStroke {
    return if (LocalIsLiquidGlass.current) {
        BorderStroke(
            width = 1.2.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f),
                    Color(0xFFBAE6FD).copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.18f),
                    Color.White.copy(alpha = 0.48f)
                )
            )
        )
    } else fallback
}

@Composable
fun GlassContainer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    fallbackColor: Color = MaterialTheme.colorScheme.surface,
    fallbackBorder: BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    tintAlpha: Float = 0.13f,
    content: @Composable BoxScope.() -> Unit
) {
    val isGlass = LocalIsLiquidGlass.current
    val finalMod = if (isGlass) {
        modifier
            .clip(shape)
            .background(Color(0xFF0E203C).copy(alpha = 0.46f), shape)
            .liquidGlassPanel(shape = shape, tintAlpha = tintAlpha)
    } else {
        modifier
            .clip(shape)
            .background(fallbackColor, shape)
            .border(fallbackBorder, shape)
    }
    Box(modifier = finalMod, content = content)
}

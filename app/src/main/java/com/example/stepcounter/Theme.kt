package com.example.stepcounter

import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

val Orange = Color(0xFFF57C00)
val Teal = Color(0xFF3BA88E)
val DarkRed = Color(0xFF7A2525)

val LocalDark = compositionLocalOf { true }

private val rounded = FontFamily(Typeface.create("sans-serif-rounded", Typeface.NORMAL))

private fun Typography.withFont(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f), headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f), bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f)
)

@Composable
fun FastStepTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 0 -> false; 1 -> true; else -> isSystemInDarkTheme() }
    val scheme = if (dark) darkColorScheme(
        primary = Orange, onPrimary = Color.White,
        background = Color(0xFF141210), onBackground = Color(0xFFF2ECE8),
        surface = Color(0xFF241F1C), onSurface = Color(0xFFF2ECE8),
        surfaceVariant = Color(0xFF241F1C), onSurfaceVariant = Color(0xFFA89E98),
        outline = Color(0xFF5A4F49)
    ) else lightColorScheme(
        primary = Orange, onPrimary = Color.White,
        background = Color(0xFFFAF6F2), onBackground = Color(0xFF1E1A17),
        surface = Color.White, onSurface = Color(0xFF1E1A17),
        surfaceVariant = Color(0xFFF1E9E3), onSurfaceVariant = Color(0xFF6E625B),
        outline = Color(0xFFCDBFB6)
    )
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme, typography = Typography().withFont(rounded), content = content)
    }
}

/** True only while the activity is in the foreground, so UI timers never tick in the background. */
@Composable
fun rememberResumed(): Boolean {
    val owner = LocalLifecycleOwner.current
    var r by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> r = true
                Lifecycle.Event.ON_PAUSE -> r = false
                else -> {}
            }
        }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    return r
}

private fun vec(stroke: Boolean, path: String): ImageVector {
    val b = ImageVector.Builder("icon", 24.dp, 24.dp, 24f, 24f)
    val nodes = PathParser().parsePathString(path).toNodes()
    if (stroke) b.addPath(
        nodes, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
    ) else b.addPath(nodes, fill = SolidColor(Color.Black))
    return b.build()
}

/** Minimalist stopwatch. */
val TimerIcon: ImageVector by lazy {
    vec(true, "M9,2 H15 M12,2 V6 M4,14 a8,8 0 1,0 16,0 a8,8 0 1,0 -16,0 M12,14 V10 M12,14 L15,16 M18.5,6.5 L19.8,5.2")
}

/** Minimalist pair of footprints. */
val FootprintIcon: ImageVector by lazy {
    vec(false,
        "M5,10 a2.5,3.5 0 1,0 5,0 a2.5,3.5 0 1,0 -5,0 z " +
            "M6,16 a1.7,1.7 0 1,0 3.4,0 a1.7,1.7 0 1,0 -3.4,0 z " +
            "M13,6 a2.5,3.5 0 1,0 5,0 a2.5,3.5 0 1,0 -5,0 z " +
            "M14,12 a1.7,1.7 0 1,0 3.4,0 a1.7,1.7 0 1,0 -3.4,0 z")
}

/** Clock with a counter-clockwise arrow. */
val HistoryIcon: ImageVector by lazy {
    vec(true, "M3,12 a9,9 0 1,0 3,-6.7 M3,4 V8 H7 M12,7 V12 L15,14")
}

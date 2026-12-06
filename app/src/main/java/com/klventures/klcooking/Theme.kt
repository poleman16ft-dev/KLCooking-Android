package com.klventures.klcooking

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The web version uses exactly these colors.
val Tomato = Color(0xFFD9531E)
val Herb = Color(0xFF4F7A3A)
val Cream = Color(0xFFFFF8F1)
val Ink = Color(0xFF2B2118)

private val scheme = lightColorScheme(
    primary = Tomato, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCB), onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Herb, onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7EBC9), onSecondaryContainer = Color(0xFF0E2A04),
    background = Cream, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFF6E9DC), onSurfaceVariant = Color(0xFF5A4636),
    outline = Color(0xFFD8C3B0), error = Color(0xFFB3261E),
)

private val type = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun KLTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
}

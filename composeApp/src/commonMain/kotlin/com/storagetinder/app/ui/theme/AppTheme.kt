package com.storagetinder.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.storagetinder.app.platform.platformDynamicColorScheme

enum class ThemeCategory(val label: String) {
    MATERIAL_YOU("material you"),
    METRO_ZUNE("windows phone / zune metro"),
    LINUX_RICING("linux ricings")
}

enum class ThemePreset(
    val title: String,
    val subtitle: String,
    val category: ThemeCategory,
    val previewBg: Color,
    val previewAccent: Color,
    val previewKeep: Color,
    val previewTrash: Color,
    val isMetroSharp: Boolean,
    val isRicingMonospaceMeta: Boolean
) {
    MATERIAL_YOU(
        title = "material you",
        subtitle = "dynamic wallpaper palette on android 12+, adaptive tonal m3 elsewhere",
        category = ThemeCategory.MATERIAL_YOU,
        previewBg = Color(0xFF141218),
        previewAccent = Color(0xFFD0BCFF),
        previewKeep = Color(0xFF7AD88A),
        previewTrash = Color(0xFFFF7B89),
        isMetroSharp = false,
        isRicingMonospaceMeta = false
    ),
    METRO_COBALT(
        title = "metro cobalt",
        subtitle = "windows phone obsidian glass with cobalt live tiles",
        category = ThemeCategory.METRO_ZUNE,
        previewBg = Color(0xFF000000),
        previewAccent = Color(0xFF0078D7),
        previewKeep = Color(0xFF00ABA9),
        previewTrash = Color(0xFFE51400),
        isMetroSharp = true,
        isRicingMonospaceMeta = false
    ),
    METRO_CRIMSON(
        title = "metro crimson",
        subtitle = "windows phone high-contrast glass & crimson accent",
        category = ThemeCategory.METRO_ZUNE,
        previewBg = Color(0xFF000000),
        previewAccent = Color(0xFFE51400),
        previewKeep = Color(0xFF60A917),
        previewTrash = Color(0xFFE51400),
        isMetroSharp = true,
        isRicingMonospaceMeta = false
    ),
    ZUNE_MAGENTA(
        title = "zune magenta",
        subtitle = "microsoft zune hd liquid glass magenta & warm orange",
        category = ThemeCategory.METRO_ZUNE,
        previewBg = Color(0xFF0B0B0B),
        previewAccent = Color(0xFFEC008C),
        previewKeep = Color(0xFF00C896),
        previewTrash = Color(0xFFF15A24),
        isMetroSharp = true,
        isRicingMonospaceMeta = false
    ),
    CATPPUCCIN_MOCHA(
        title = "catppuccin mocha",
        subtitle = "soothing pastel dark linux rice with mauve, green & red",
        category = ThemeCategory.LINUX_RICING,
        previewBg = Color(0xFF1E1E2E),
        previewAccent = Color(0xFFCBA6F7),
        previewKeep = Color(0xFFA6E3A1),
        previewTrash = Color(0xFFF38BA8),
        isMetroSharp = false,
        isRicingMonospaceMeta = true
    ),
    NORD(
        title = "nord",
        subtitle = "arctic, north-bluish hyprland/sway frost palette",
        category = ThemeCategory.LINUX_RICING,
        previewBg = Color(0xFF2E3440),
        previewAccent = Color(0xFF88C0D0),
        previewKeep = Color(0xFFA3BE8C),
        previewTrash = Color(0xFFBF616A),
        isMetroSharp = false,
        isRicingMonospaceMeta = true
    ),
    GRUVBOX_DARK(
        title = "gruvbox dark",
        subtitle = "retro groove warm amber & earthy terminal contrast",
        category = ThemeCategory.LINUX_RICING,
        previewBg = Color(0xFF282828),
        previewAccent = Color(0xFFFE8019),
        previewKeep = Color(0xFFB8BB26),
        previewTrash = Color(0xFFFB4934),
        isMetroSharp = true,
        isRicingMonospaceMeta = true
    ),
    TOKYO_NIGHT(
        title = "tokyo night",
        subtitle = "neon-lit midnight neovim & i3wm aesthetic",
        category = ThemeCategory.LINUX_RICING,
        previewBg = Color(0xFF1A1B26),
        previewAccent = Color(0xFF7AA2F7),
        previewKeep = Color(0xFF9ECE6A),
        previewTrash = Color(0xFFF7768E),
        isMetroSharp = false,
        isRicingMonospaceMeta = true
    ),
    ROSE_PINE(
        title = "rosé pine",
        subtitle = "all natural pine, faux fur & muted soho vibes",
        category = ThemeCategory.LINUX_RICING,
        previewBg = Color(0xFF191724),
        previewAccent = Color(0xFFEBBCBA),
        previewKeep = Color(0xFF9CCFD8),
        previewTrash = Color(0xFFEB6F92),
        isMetroSharp = false,
        isRicingMonospaceMeta = true
    )
}

@Immutable
data class ExtendedColors(
    val keepAccent: Color,
    val trashAccent: Color,
    val tileSurface: Color,
    val glassSurface: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val glassTint: Color,
    val eyebrowColor: Color,
    val isMetroSharp: Boolean,
    val isRicingMonospaceMeta: Boolean,
    val cardCornerRadius: Dp
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        keepAccent = Color(0xFF00C896),
        trashAccent = Color(0xFFF15A24),
        tileSurface = Color(0xFF161616),
        glassSurface = Color(0x99161616),
        glassBorderTop = Color(0x3DFFFFFF),
        glassBorderBottom = Color(0x12FFFFFF),
        glassTint = Color(0x22EC008C),
        eyebrowColor = Color(0xFFAAAAAA),
        isMetroSharp = true,
        isRicingMonospaceMeta = false,
        cardCornerRadius = 10.dp
    )
}

@Composable
fun StorageTinderTheme(
    preset: ThemePreset,
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val dynamicScheme = if (preset == ThemePreset.MATERIAL_YOU) {
        platformDynamicColorScheme(darkTheme)
    } else {
        null
    }

    val colorScheme = dynamicScheme ?: resolveStaticColorScheme(preset, darkTheme)

    val isLight = preset == ThemePreset.MATERIAL_YOU && !darkTheme
    val extended = ExtendedColors(
        keepAccent = preset.previewKeep,
        trashAccent = preset.previewTrash,
        tileSurface = colorScheme.surfaceVariant,
        glassSurface = colorScheme.surfaceVariant.copy(alpha = if (isLight) 0.72f else 0.56f),
        glassBorderTop = if (isLight) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f),
        glassBorderBottom = if (isLight) colorScheme.onSurface.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.06f),
        glassTint = colorScheme.primary.copy(alpha = 0.14f),
        eyebrowColor = colorScheme.onSurfaceVariant,
        isMetroSharp = preset.isMetroSharp,
        isRicingMonospaceMeta = preset.isRicingMonospaceMeta,
        cardCornerRadius = if (preset.isMetroSharp) 10.dp else 24.dp
    )

    val shapes = if (preset.isMetroSharp) {
        Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(10.dp),
            large = RoundedCornerShape(12.dp),
            extraLarge = RoundedCornerShape(16.dp)
        )
    } else {
        Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(30.dp)
        )
    }

    val metaFamily = if (preset.isRicingMonospaceMeta) FontFamily.Monospace else FontFamily.SansSerif
    val typography = Typography(
        displaySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Light,
            fontSize = 36.sp,
            lineHeight = 40.sp,
            letterSpacing = (-1.0).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Light,
            fontSize = 26.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.5).sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 24.sp
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 20.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = metaFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp
        ),
        labelSmall = TextStyle(
            fontFamily = metaFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 1.2.sp
        )
    )

    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}

private fun resolveStaticColorScheme(preset: ThemePreset, darkTheme: Boolean): ColorScheme {
    return when (preset) {
        ThemePreset.MATERIAL_YOU -> if (darkTheme) {
            darkColorScheme(
                primary = Color(0xFFD0BCFF),
                onPrimary = Color(0xFF381E72),
                secondary = Color(0xFFCCC2DC),
                onSecondary = Color(0xFF332D41),
                background = Color(0xFF141218),
                onBackground = Color(0xFFE6E0E9),
                surface = Color(0xFF1D1B20),
                onSurface = Color(0xFFE6E0E9),
                surfaceVariant = Color(0xFF2B2930),
                onSurfaceVariant = Color(0xFFCAC4D0),
                error = Color(0xFFF2B8B5)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF6750A4),
                onPrimary = Color.White,
                secondary = Color(0xFF625B71),
                onSecondary = Color.White,
                background = Color(0xFFFEF7FF),
                onBackground = Color(0xFF1D1B20),
                surface = Color(0xFFF3EDF7),
                onSurface = Color(0xFF1D1B20),
                surfaceVariant = Color(0xFFE7E0EC),
                onSurfaceVariant = Color(0xFF49454F),
                error = Color(0xFFB3261E)
            )
        }

        ThemePreset.METRO_COBALT -> darkColorScheme(
            primary = Color(0xFF0078D7),
            onPrimary = Color.White,
            secondary = Color(0xFF00ABA9),
            onSecondary = Color.White,
            background = Color(0xFF05070B),
            onBackground = Color(0xFFFFFFFF),
            surface = Color(0xFF10141C),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF1A2230),
            onSurfaceVariant = Color(0xFFA6B4C8),
            error = Color(0xFFE51400)
        )

        ThemePreset.METRO_CRIMSON -> darkColorScheme(
            primary = Color(0xFFE51400),
            onPrimary = Color.White,
            secondary = Color(0xFFFA6800),
            onSecondary = Color.White,
            background = Color(0xFF070506),
            onBackground = Color(0xFFFFFFFF),
            surface = Color(0xFF141012),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF221A1D),
            onSurfaceVariant = Color(0xFFBBA8AD),
            error = Color(0xFFE51400)
        )

        ThemePreset.ZUNE_MAGENTA -> darkColorScheme(
            primary = Color(0xFFEC008C),
            onPrimary = Color.White,
            secondary = Color(0xFFF15A24),
            onSecondary = Color.White,
            background = Color(0xFF09070B),
            onBackground = Color(0xFFF6F6F6),
            surface = Color(0xFF15121A),
            onSurface = Color(0xFFF6F6F6),
            surfaceVariant = Color(0xFF231D2A),
            onSurfaceVariant = Color(0xFFB8B0C2),
            error = Color(0xFFF15A24)
        )

        ThemePreset.CATPPUCCIN_MOCHA -> darkColorScheme(
            primary = Color(0xFFCBA6F7),
            onPrimary = Color(0xFF11111B),
            secondary = Color(0xFF89B4FA),
            onSecondary = Color(0xFF11111B),
            background = Color(0xFF1E1E2E),
            onBackground = Color(0xFFCDD6F4),
            surface = Color(0xFF181825),
            onSurface = Color(0xFFCDD6F4),
            surfaceVariant = Color(0xFF313244),
            onSurfaceVariant = Color(0xFFA6ADC8),
            error = Color(0xFFF38BA8)
        )

        ThemePreset.NORD -> darkColorScheme(
            primary = Color(0xFF88C0D0),
            onPrimary = Color(0xFF2E3440),
            secondary = Color(0xFF81A1C1),
            onSecondary = Color(0xFF2E3440),
            background = Color(0xFF2E3440),
            onBackground = Color(0xFFECEFF4),
            surface = Color(0xFF3B4252),
            onSurface = Color(0xFFECEFF4),
            surfaceVariant = Color(0xFF434C5E),
            onSurfaceVariant = Color(0xFFD8DEE9),
            error = Color(0xFFBF616A)
        )

        ThemePreset.GRUVBOX_DARK -> darkColorScheme(
            primary = Color(0xFFFE8019),
            onPrimary = Color(0xFF1D2021),
            secondary = Color(0xFFFABD2F),
            onSecondary = Color(0xFF1D2021),
            background = Color(0xFF282828),
            onBackground = Color(0xFFEBDBB2),
            surface = Color(0xFF32302F),
            onSurface = Color(0xFFEBDBB2),
            surfaceVariant = Color(0xFF3C3836),
            onSurfaceVariant = Color(0xFFBDAE93),
            error = Color(0xFFFB4934)
        )

        ThemePreset.TOKYO_NIGHT -> darkColorScheme(
            primary = Color(0xFF7AA2F7),
            onPrimary = Color(0xFF16161E),
            secondary = Color(0xFFBB9AF7),
            onSecondary = Color(0xFF16161E),
            background = Color(0xFF1A1B26),
            onBackground = Color(0xFFC0CAF5),
            surface = Color(0xFF24283B),
            onSurface = Color(0xFFC0CAF5),
            surfaceVariant = Color(0xFF2F3549),
            onSurfaceVariant = Color(0xFF9AA5CE),
            error = Color(0xFFF7768E)
        )

        ThemePreset.ROSE_PINE -> darkColorScheme(
            primary = Color(0xFFEBBCBA),
            onPrimary = Color(0xFF191724),
            secondary = Color(0xFFC4A7E7),
            onSecondary = Color(0xFF191724),
            background = Color(0xFF191724),
            onBackground = Color(0xFFE0DEF4),
            surface = Color(0xFF1F1D2E),
            onSurface = Color(0xFFE0DEF4),
            surfaceVariant = Color(0xFF26233A),
            onSurfaceVariant = Color(0xFF908CAA),
            error = Color(0xFFEB6F92)
        )
    }
}

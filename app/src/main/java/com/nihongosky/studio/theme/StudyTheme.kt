package com.nihongosky.studio.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nihongosky.studio.R

@Immutable
data class StudioPalette(
    val id: String,
    val name: String,
    val subtitle: String,
    val isDark: Boolean,
    val bgCanvas: Color,
    val bgSide: Color,
    val bgCard: Color,
    val bgElevated: Color,
    val bgSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val hanko: Color,
    val sakura: Color,
    val jade: Color,
    val gold: Color,
    val warn: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val onAccent: Color,
)

// Exact 6 live Figma Variable theme modes (slightly brightened muted/secondary contrast for easy reading!)
val AllStudioPalettes = listOf(
    StudioPalette(
        id = "sumi", name = "Sumi", subtitle = "Twilight Ink", isDark = true,
        bgCanvas = Color(0xFF0E0E14), bgSide = Color(0xFF14141D), bgCard = Color(0xFF191924),
        bgElevated = Color(0xFF222230), bgSoft = Color(0xFF29293A),
        textPrimary = Color(0xFFF5F3EE), textSecondary = Color(0xFFB8B6C8), textMuted = Color(0xFF8C8AA0),
        accent = Color(0xFF6FA8FF), hanko = Color(0xFFE24E5E), sakura = Color(0xFFF4A5C0),
        jade = Color(0xFF42D3A0), gold = Color(0xFFF7BC56), warn = Color(0xFFF98A52),
        borderSubtle = Color(0x1EFFFFFF), borderStrong = Color(0x3DFFFFFF), onAccent = Color(0xFF0E0E14),
    ),
    StudioPalette(
        id = "washi", name = "Washi", subtitle = "Rice Paper", isDark = false,
        bgCanvas = Color(0xFFEDEAE2), bgSide = Color(0xFFE3DFD5), bgCard = Color(0xFFF8F6F0),
        bgElevated = Color(0xFFFFFFFF), bgSoft = Color(0xFFEFECE4),
        textPrimary = Color(0xFF191716), textSecondary = Color(0xFF4D4943), textMuted = Color(0xFF726D65),
        accent = Color(0xFF2557D6), hanko = Color(0xFFD13B4B), sakura = Color(0xFFC44D7C),
        jade = Color(0xFF0D8A62), gold = Color(0xFFA86B00), warn = Color(0xFFC9541C),
        borderSubtle = Color(0x1E191716), borderStrong = Color(0x40191716), onAccent = Color(0xFFFFFFFF),
    ),
    StudioPalette(
        id = "butter", name = "Butter", subtitle = "Cream Notes", isDark = false,
        bgCanvas = Color(0xFFEFE7C9), bgSide = Color(0xFFE5DBB8), bgCard = Color(0xFFF8F2D9),
        bgElevated = Color(0xFFFCF8E8), bgSoft = Color(0xFFECE2C0),
        textPrimary = Color(0xFF262318), textSecondary = Color(0xFF564E38), textMuted = Color(0xFF786E53),
        accent = Color(0xFF7A5A00), hanko = Color(0xFFC4453C), sakura = Color(0xFFB5486F),
        jade = Color(0xFF2E7052), gold = Color(0xFF8C6200), warn = Color(0xFFBF591E),
        borderSubtle = Color(0x282D2A1E), borderStrong = Color(0x4D2D2A1E), onAccent = Color(0xFFFFFFFF),
    ),
    StudioPalette(
        id = "ember", name = "Ember", subtitle = "Lantern Glow", isDark = true,
        bgCanvas = Color(0xFF14100D), bgSide = Color(0xFF1B1511), bgCard = Color(0xFF221B16),
        bgElevated = Color(0xFF2D241D), bgSoft = Color(0xFF362B23),
        textPrimary = Color(0xFFF2E8D5), textSecondary = Color(0xFFC4B397), textMuted = Color(0xFF94846C),
        accent = Color(0xFFE8AE66), hanko = Color(0xFFE46060), sakura = Color(0xFFECA0B0),
        jade = Color(0xFF94CE8F), gold = Color(0xFFF4C062), warn = Color(0xFFF28250),
        borderSubtle = Color(0x24EDE2CC), borderStrong = Color(0x5CE3A861), onAccent = Color(0xFF14100D),
    ),
    StudioPalette(
        id = "forest", name = "Forest", subtitle = "Cedar Moss", isDark = true,
        bgCanvas = Color(0xFF111916), bgSide = Color(0xFF16201C), bgCard = Color(0xFF1C2924),
        bgElevated = Color(0xFF24352E), bgSoft = Color(0xFF2B3F37),
        textPrimary = Color(0xFFDFEBDC), textSecondary = Color(0xFFA7BCAE), textMuted = Color(0xFF7B9182),
        accent = Color(0xFF97CF9E), hanko = Color(0xFFE26C6C), sakura = Color(0xFFE5A9BE),
        jade = Color(0xFFC9E08A), gold = Color(0xFFECC26E), warn = Color(0xFFEA9359),
        borderSubtle = Color(0x22D8E3D5), borderStrong = Color(0x5C91C798), onAccent = Color(0xFF111916),
    ),
    StudioPalette(
        id = "plum", name = "Plum", subtitle = "Wisteria Dusk", isDark = true,
        bgCanvas = Color(0xFF17141E), bgSide = Color(0xFF1E1A27), bgCard = Color(0xFF252030),
        bgElevated = Color(0xFF312A3E), bgSoft = Color(0xFF3A3249),
        textPrimary = Color(0xFFE8E2F0), textSecondary = Color(0xFFB7AEC4), textMuted = Color(0xFF8B8299),
        accent = Color(0xFFC5A6E8), hanko = Color(0xFFEA6E84), sakura = Color(0xFFF4AED0),
        jade = Color(0xFF92CFAF), gold = Color(0xFFF5C56E), warn = Color(0xFFF09166),
        borderSubtle = Color(0x22E2DCE9), borderStrong = Color(0x5CBD9EE0), onAccent = Color(0xFF17141E),
    ),
)

fun paletteById(id: String): StudioPalette =
    AllStudioPalettes.firstOrNull { it.id == id } ?: AllStudioPalettes.first()

val LocalStudioPalette = staticCompositionLocalOf { AllStudioPalettes.first() }

// TRUE static instanced TTFs (OS/2 weight 400/500/600/700)!
// Fixes the Android variable-font bug where NotoSansJP-VF defaulted to Thin (100) and NotoSerifJP-VF defaulted to ExtraLight (200)!
val NotoSansJp = FontFamily(
    Font(R.font.noto_sans_jp_regular, weight = FontWeight.Normal),
    Font(R.font.noto_sans_jp_medium, weight = FontWeight.Medium),
    Font(R.font.noto_sans_jp_semibold, weight = FontWeight.SemiBold),
    Font(R.font.noto_sans_jp_bold, weight = FontWeight.Bold),
)

val NotoSerifJp = FontFamily(
    Font(R.font.noto_serif_jp_medium, weight = FontWeight.Normal),
    Font(R.font.noto_serif_jp_medium, weight = FontWeight.Medium),
    Font(R.font.noto_serif_jp_bold, weight = FontWeight.SemiBold),
    Font(R.font.noto_serif_jp_bold, weight = FontWeight.Bold),
)

// Sekai v2.1 Mobile Type Scale (11sp minimum floor, sturdy strokes!)
val StudioTypography = Typography(
    displayLarge = TextStyle(fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 58.sp, lineHeight = 64.sp),
    headlineMedium = TextStyle(fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = NotoSerifJp, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = NotoSansJp, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = NotoSansJp, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.5.sp),
)

@Composable
fun NihongoStudioTheme(
    palette: StudioPalette,
    content: @Composable () -> Unit,
) {
    val scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.sakura,
            tertiary = palette.jade,
            background = palette.bgCanvas,
            surface = palette.bgCard,
            surfaceVariant = palette.bgElevated,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderSubtle,
            error = palette.hanko,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.sakura,
            tertiary = palette.jade,
            background = palette.bgCanvas,
            surface = palette.bgCard,
            surfaceVariant = palette.bgElevated,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderSubtle,
            error = palette.hanko,
        )
    }

    CompositionLocalProvider(LocalStudioPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = StudioTypography,
            content = content,
        )
    }
}

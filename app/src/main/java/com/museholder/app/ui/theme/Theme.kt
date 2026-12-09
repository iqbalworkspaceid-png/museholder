package com.museholder.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.museholder.app.data.ThemeMode

/**
 * Tema "Claude" My.Muse, dari mockup UI baru Iqbal:
 * latar ivory hangat + aksen clay di mode terang, slate gelap hangat
 * dengan aksen clay yang sama di mode malam. Judul pakai serif,
 * isi pakai sans (default sistem).
 */

// ---- Terang: ivory, slate, clay, oat ----
private val Clay = Color(0xFFD97757)
private val ClayHover = Color(0xFFC15F3C)
private val ClaySoft = Color(0xFFF6E9E1)
private val ClayInk = Color(0xFF9A4526)
private val Mint = Color(0xFF527A4E)
private val MintSoft = Color(0xFFE4EDDD)
private val MintInk = Color(0xFF3E6239)
private val Amber = Color(0xFF9A6B1E)
private val AmberSoft = Color(0xFFF6ECD4)
private val AmberInk = Color(0xFF5F4A1C)
private val Rose = Color(0xFFA63A2E)
private val RoseSoft = Color(0xFFFAECE4)
private val RoseInk = Color(0xFF6B4638)
private val InkButton = Color(0xFF1F1E1D)

// ---- Gelap: slate gelap hangat, clay tetap ----
private val DarkClayInk = Color(0xFFE8A183)
private val DarkMint = Color(0xFF8FBC8A)
private val DarkMintSoft = Color(0xFF2E3B2A)
private val DarkMintInk = Color(0xFFA9CF9F)
private val DarkAmber = Color(0xFFD9A94A)
private val DarkAmberSoft = Color(0xFF3A3220)
private val DarkAmberInk = Color(0xFFE8C98A)
private val DarkRose = Color(0xFFE08A7A)
private val DarkRoseSoft = Color(0xFF3A2A24)
private val DarkRoseInk = Color(0xFFE8B4A0)
private val DarkInkButton = Color(0xFFF5F4ED)

private val LightColors = lightColorScheme(
    primary = Clay,
    onPrimary = Color.White,
    primaryContainer = ClaySoft,
    onPrimaryContainer = ClayInk,
    secondary = Mint,
    onSecondary = Color.White,
    secondaryContainer = MintSoft,
    onSecondaryContainer = MintInk,
    tertiary = Amber,
    onTertiary = Color.White,
    tertiaryContainer = AmberSoft,
    onTertiaryContainer = AmberInk,
    background = Color(0xFFFAF9F5),
    onBackground = Color(0xFF141413),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141413),
    surfaceVariant = Color(0xFFF5F4ED),
    onSurfaceVariant = Color(0xFF5E5D59),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F4ED),
    surfaceContainer = Color(0xFFF0EEE6),
    surfaceContainerHigh = Color(0xFFE8E6DC),
    outline = Color(0xFFD1CFC5),
    outlineVariant = Color(0xFFE6E3D8),
    error = Rose,
    onError = Color.White,
    errorContainer = Color(0xFFF7E3DC),
    onErrorContainer = RoseInk,
    inverseSurface = InkButton,
    inverseOnSurface = Color(0xFFFAF9F5)
)

private val DarkColors = darkColorScheme(
    primary = Clay,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A2C20),
    onPrimaryContainer = DarkClayInk,
    secondary = DarkMint,
    onSecondary = Color(0xFF1F1E1D),
    secondaryContainer = DarkMintSoft,
    onSecondaryContainer = DarkMintInk,
    tertiary = DarkAmber,
    onTertiary = Color(0xFF1F1E1D),
    tertiaryContainer = DarkAmberSoft,
    onTertiaryContainer = DarkAmberInk,
    background = Color(0xFF262624),
    onBackground = Color(0xFFF5F4ED),
    surface = Color(0xFF30302E),
    onSurface = Color(0xFFF5F4ED),
    surfaceVariant = Color(0xFF2B2B29),
    onSurfaceVariant = Color(0xFFC2C0B6),
    surfaceContainerLowest = Color(0xFF1F1E1D),
    surfaceContainerLow = Color(0xFF2B2B29),
    surfaceContainer = Color(0xFF30302E),
    surfaceContainerHigh = Color(0xFF3A3A37),
    outline = Color(0xFF4A4A46),
    outlineVariant = Color(0xFF3E3E3B),
    error = DarkRose,
    onError = Color(0xFF1F1E1D),
    errorContainer = DarkRoseSoft,
    onErrorContainer = DarkRoseInk,
    inverseSurface = DarkInkButton,
    inverseOnSurface = Color(0xFF262624)
)

/** Warna tambahan dari mockup yang tidak ada di colorScheme Material. */
object ClayExtra {
    /** Bubble pesan sendiri: #F0EEE6 terang, #393937 gelap. */
    val myMessageLight = Color(0xFFF0EEE6)
    val myMessageDark = Color(0xFF393937)

    /** Warna aksen clay saat hover/ditekan. */
    val clayHover = ClayHover

    /** Tombol gelap (ink): #1F1E1D terang, #F5F4ED gelap. */
    val inkButtonLight = InkButton
    val inkButtonDark = DarkInkButton
}

/** Warna avatar huruf per akun, deterministik dari id akun. */
private val AvatarPalette = listOf(
    Color(0xFFC15F3C), // clay
    Color(0xFF527A4E), // mint
    Color(0xFF9A6B1E), // amber
    Color(0xFF3D5A80), // biru
    Color(0xFF6B4E8E), // ungu
    Color(0xFFA63A2E) // rose
)

fun avatarColorFor(id: String): Color {
    val index = (id.hashCode() and Int.MAX_VALUE) % AvatarPalette.size
    return AvatarPalette[index]
}

/** Huruf pertama nama tampilan, seperti avatar mockup. */
fun initialOf(displayName: String): String {
    val parts = displayName.trim().split(Regex("\\s+"))
    val word = if (parts.size > 1 && parts[0].equals("akun", ignoreCase = true)) {
        parts[1]
    } else {
        parts.firstOrNull().orEmpty()
    }
    return (word.firstOrNull() ?: 'A').uppercaseChar().toString()
}

private val Serif = FontFamily.Serif

private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 46.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 38.sp, letterSpacing = (-0.5).sp),
    displaySmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 32.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 30.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 26.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 22.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 21.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
)

@Composable
fun MuseHolderTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content
    )
}
